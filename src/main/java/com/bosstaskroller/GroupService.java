package com.bosstaskroller;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
import lombok.Getter;
import lombok.Setter;
import lombok.Value;

/**
 * Gives everyone in the RuneLite party the same task and the same bingo cards. The group task and the race are
 * completed by everyone on their own, the team card together. The owner of the party rolls and corrects kills.
 * Use it on the Swing thread only. Messages come from other players, so they are checked before use.
 */
class GroupService
{
	private static final int MAX_AMOUNT = 2_000_000_000;
	private static final int MAX_KILLS = 99_999;
	private static final long MAX_VALUE = 1_000_000_000_000L;
	private static final int MAX_VERSION = 1_000_000_000;
	private static final int MAX_PLAYERS = 100;
	private static final int MAX_NAME = 20;
	private static final long DAY = 24 * 60 * Task.MINUTE;

	private final TaskService service;
	@Getter
	private final PartyLink party;
	private final Map<Long, BossTaskRollerProgress> members = new LinkedHashMap<>();
	private final Map<Long, BossTaskRollerBingoProgress> racers = new LinkedHashMap<>();
	/** Players on the team card who are here now. */
	private final Map<Long, String> teamMembers = new HashMap<>();
	/** The newest of this party, kept for when an account logs in. */
	private BossTaskRollerTask lastTask;
	private final Map<BingoKind, BossTaskRollerBingo> lastCards = new EnumMap<>(BingoKind.class);
	private final Map<String, BossTaskRollerShare> lastShares = new LinkedHashMap<>();
	/** The owner's member id while they are here and are someone else. */
	private Long ownerMember;
	/** This player asked for a new party and owns it once it's there. */
	private boolean creating;
	/** What the party heard last, to send only changes. */
	private String sentProgress = "";
	private String sentRace = "";
	private String sentShare = "";
	/** Whether something arrived that the player has not looked at yet. */
	@Getter
	@Setter
	private boolean newTask;
	@Getter
	@Setter
	private boolean newCard;
	/** Told what the others do. */
	@Setter
	private Consumer<String> onNews = s -> { };

	/** How far another member is with the group task. */
	@Value
	static class Member
	{
		long id;
		String name;
		BossTaskRollerProgress progress;
	}

	/** How far one player is in the race. */
	@Value
	static class Standing
	{
		long member;
		String name;
		boolean me;
		int squares;
		int lines;
		long lineAt;
		long cardAt;
		int[] kills;

		int getDone()
		{
			return Integer.bitCount(squares);
		}

		boolean has(int square)
		{
			return (squares >> square & 1) == 1;
		}

		/** Kills on a square, or -1 if this player's version doesn't tell. */
		int getKills(int square)
		{
			return kills == null || square >= kills.length ? -1 : Math.max(0, Math.min(MAX_KILLS, kills[square]));
		}
	}

	GroupService(TaskService service, PartyLink party)
	{
		this.service = service;
		this.party = party;
	}

	// ---------- the owner

	/** Starts a party that this player owns. */
	void createParty()
	{
		creating = true;
		party.create();
	}

	void joinParty(String code)
	{
		creating = false;
		party.join(code);
	}

	@Nullable
	Owners.Owner getOwner()
	{
		return party.isInParty() ? service.getOwners().get(party.getCode()) : null;
	}

	/** Whether this player owns the party. */
	boolean isOwner()
	{
		Owners.Owner o = getOwner();
		return o != null && o.isMe();
	}

	/** Whether this player may correct kills on something of this party, also while not in it. */
	boolean canAdjust(@Nullable String ofParty)
	{
		Owners.Owner o = service.getOwners().get(ofParty);
		return o != null && o.isMe();
	}

	/** Name of the owner, or null if the party has none. */
	@Nullable
	String getOwnerName()
	{
		Owners.Owner o = getOwner();
		return o == null ? null : o.isMe() ? "You" : ownerMember != null ? party.getName(ownerMember) : o.getName();
	}

	/** Makes this player the owner of a party that has none, such as one made with RuneLite's own party panel. */
	void becomeOwner()
	{
		if (party.isInParty() && getOwner() == null)
		{
			service.getOwners().put(new Owners.Owner(party.getCode(), UUID.randomUUID().toString(),
				System.currentTimeMillis(), cleanName(party.getMyName()), true));
			sendOwner();
		}
	}

	private void sendOwner()
	{
		Owners.Owner o = getOwner();
		if (o != null)
		{
			party.send(new BossTaskRollerOwner(o.getId(), o.getSince(), o.isMe() ? cleanName(party.getMyName()) : o.getName(), o.isMe()));
		}
	}

	void onOwner(BossTaskRollerOwner m)
	{
		if (party.isMe(m.getMemberId()) || !party.isInParty() || !isValidId(m.getId())
			|| m.getSince() <= 0 || !isValidTime(m.getSince()))
		{
			return;
		}
		Owners.Owner known = getOwner();
		boolean same = known != null && known.getId().equals(m.getId());
		// The first one to claim the party keeps it
		if (known != null && !same && !isLater(known.getId(), known.getSince(), m.getId(), m.getSince()))
		{
			sendOwner();
			return;
		}
		if (same && known.isMe())
		{
			return;
		}
		if (!same)
		{
			ownerMember = null;
		}
		if (m.isMe())
		{
			ownerMember = m.getMemberId();
		}
		String name = same && !m.isMe() ? known.getName() : cleanName(m.getName());
		service.getOwners().put(new Owners.Owner(party.getCode(), m.getId(), m.getSince(), name, false));
	}

	/** Changes the kills of another member, on the group task if the square is -1. Only their own plugin can do it. */
	void adjust(long member, BingoKind kind, int square, int delta)
	{
		Bingo b = square < 0 ? null : service.getBingo(kind);
		String id = square < 0 ? service.getGroupId() : b == null ? null : b.getId();
		if (isOwner() && id != null)
		{
			party.send(new BossTaskRollerAdjust(id, member, square, delta));
		}
	}

	void onAdjust(BossTaskRollerAdjust m)
	{
		if (ownerMember == null || ownerMember != m.getMemberId() || isOwner() || !party.isMe(m.getMember())
			|| m.getId() == null || Math.abs(m.getDelta()) != 1 || !service.getStore().isReady())
		{
			return;
		}
		Task t = null;
		Bingo race = service.getRace();
		if (m.getSquare() == -1 && m.getId().equals(service.getGroupId()))
		{
			t = service.getGroup();
		}
		else if (race != null && m.getId().equals(race.getId()) && m.getSquare() >= 0 && m.getSquare() < race.getCells().size())
		{
			t = race.getCells().get(m.getSquare());
		}
		if (t != null && t.getGoal() != GoalType.GP)
		{
			service.adjust(t, m.getDelta());
			sendChanges();
		}
	}

	// ---------- rolling

	/** Rolls a task for everyone in the party. */
	boolean roll()
	{
		Task t = isOwner() ? service.createTask(service.getGroup()) : null;
		if (t == null)
		{
			return false;
		}
		startTask(UUID.randomUUID().toString(), next(service.getGroupAt(), service.getGroupParty()), t);
		sendTask();
		return true;
	}

	/** Makes a race or team card for everyone in the party. */
	boolean rollCard(BingoKind kind, int size)
	{
		Bingo b = isOwner() ? service.createBingo(size) : null;
		if (b == null)
		{
			return false;
		}
		Bingo old = service.getBingo(kind);
		b.setStartedAt(old == null ? System.currentTimeMillis() : next(old.getStartedAt(), old.getParty()));
		startCard(kind, UUID.randomUUID().toString(), b);
		sendCard(kind);
		sendCardProgress(kind);
		return true;
	}

	/** The newest roll wins, so a new one has to be later than the last, even if the clocks of the players differ. */
	private long next(long at, String ofParty)
	{
		long now = System.currentTimeMillis();
		return isThisParty(ofParty) ? Math.max(now, at + 1) : now;
	}

	private void startTask(String id, long at, Task t)
	{
		t.setGroup(true);
		t.setRolledAt(System.currentTimeMillis());
		service.setGroup(id, at, party.getCode(), t);
		sendProgress();
	}

	private void startCard(BingoKind kind, String id, Bingo b)
	{
		b.setId(id);
		b.setParty(party.getCode());
		b.getCells().forEach(t -> t.setGroup(true));
		if (kind == BingoKind.TEAM)
		{
			b.setPlayer(UUID.randomUUID().toString());
		}
		service.setBingo(kind, b);
	}

	// ---------- sending

	private boolean isThisParty(@Nullable String code)
	{
		return Objects.equals(code, party.getCode());
	}

	/** Tells the party what this player did since the last time. */
	void sendChanges()
	{
		if (!progressKey().equals(sentProgress))
		{
			sendProgress();
		}
		if (!raceKey().equals(sentRace))
		{
			sendCardProgress(BingoKind.RACE);
		}
		if (!shareKey().equals(sentShare))
		{
			sendCardProgress(BingoKind.TEAM);
		}
	}

	private String progressKey()
	{
		Task t = service.getGroup();
		// Clocks only once a minute
		return t == null ? "" : service.getGroupId() + " " + t.getKills() + " " + t.getTotalValue() + " "
			+ t.getElapsed() / Task.MINUTE + " " + t.isComplete();
	}

	private String raceKey()
	{
		Bingo b = service.getRace();
		return b == null ? "" : b.getId() + " " + b.getSquares() + " " + Arrays.toString(kills(b));
	}

	private String shareKey()
	{
		Bingo b = service.getTeam();
		return b == null || b.getOwnShare() == null ? "" : b.getId() + " " + b.getOwnShare().getVersion();
	}

	private static int[] kills(Bingo b)
	{
		return b.getCells().stream().mapToInt(Task::getKills).toArray();
	}

	private void sendTask()
	{
		Task t = service.getGroup();
		// A task from another party is this player's own business
		if (t != null && party.isInParty() && isThisParty(service.getGroupParty()))
		{
			lastTask = new BossTaskRollerTask(service.getGroupId(), t.getBossId(), t.getGoal(), t.getAmount(), service.getGroupAt());
			party.send(lastTask);
		}
	}

	private void sendCard(BingoKind kind)
	{
		Bingo b = service.getBingo(kind);
		if (b != null && party.isInParty() && isThisParty(b.getParty()))
		{
			List<BossTaskRollerBingo.Square> squares = b.getCells().stream()
				.map(t -> new BossTaskRollerBingo.Square(t.getBossId(), t.getGoal(), t.getAmount())).collect(Collectors.toList());
			BossTaskRollerBingo m = kind == BingoKind.TEAM
				? new BossTaskRollerTeamBingo(b.getId(), b.getStartedAt(), b.getSize(), squares)
				: new BossTaskRollerBingo(b.getId(), b.getStartedAt(), b.getSize(), squares);
			lastCards.put(kind, m);
			party.send(m);
		}
	}

	private void sendProgress()
	{
		sentProgress = progressKey();
		Task t = service.getGroup();
		if (t != null && party.isInParty())
		{
			party.send(new BossTaskRollerProgress(service.getGroupId(), t.getKills(), t.getTotalValue(), t.getElapsed(), t.isComplete()));
		}
	}

	private void sendCardProgress(BingoKind kind)
	{
		Bingo b = service.getBingo(kind);
		if (kind == BingoKind.TEAM)
		{
			sentShare = shareKey();
			if (b != null && b.getOwnShare() != null)
			{
				sendShare(b, b.getPlayer());
			}
			return;
		}
		sentRace = raceKey();
		if (b != null && party.isInParty())
		{
			party.send(new BossTaskRollerBingoProgress(b.getId(), b.getSquares(), b.getLineAt(), b.getCardAt(), kills(b)));
		}
	}

	private void sendShare(Bingo b, String player)
	{
		if (party.isInParty() && isThisParty(b.getParty()))
		{
			Share s = b.getShares().get(player);
			boolean own = player.equals(b.getPlayer());
			if (own && party.getMyName() != null)
			{
				s.setName(cleanName(party.getMyName()));
			}
			party.send(new BossTaskRollerShare(b.getId(), player, s.getName(), s.getVersion(), s.getParts(), own));
		}
	}

	// ---------- receiving

	/** Someone, maybe this player, just joined and needs to hear what the group is doing. */
	void onJoin()
	{
		sendOwner();
		sendTask();
		sendProgress();
		sendCard(BingoKind.RACE);
		sendCardProgress(BingoKind.RACE);
		sendCard(BingoKind.TEAM);
		sendCardProgress(BingoKind.TEAM);
		Bingo team = service.getTeam();
		if (team != null)
		{
			// Speak for those who are away
			Set<String> here = new HashSet<>(teamMembers.values());
			new ArrayList<>(team.getShares().keySet()).stream()
				.filter(p -> !p.equals(team.getPlayer()) && !here.contains(p)).forEach(p -> sendShare(team, p));
		}
	}

	/** Another account logged in. It may have missed what the group is doing. */
	void onAccount()
	{
		takeTask();
		takeCard(BingoKind.RACE);
		takeCard(BingoKind.TEAM);
		new ArrayList<>(lastShares.values()).forEach(this::takeShare);
		onJoin();
	}

	void onLeave(long memberId)
	{
		members.remove(memberId);
		racers.remove(memberId);
		teamMembers.remove(memberId);
		if (ownerMember != null && ownerMember == memberId)
		{
			ownerMember = null;
		}
	}

	void onPartyChanged()
	{
		members.clear();
		racers.clear();
		teamMembers.clear();
		lastTask = null;
		lastCards.clear();
		lastShares.clear();
		ownerMember = null;
		if (creating && party.isInParty())
		{
			creating = false;
			becomeOwner();
		}
	}

	void onTask(BossTaskRollerTask m)
	{
		if (!party.isMe(m.getMemberId()) && isValid(m)
			&& (lastTask == null || isLater(m.getId(), m.getRolledAt(), lastTask.getId(), lastTask.getRolledAt())))
		{
			lastTask = m;
			takeTask();
		}
	}

	void onCard(BossTaskRollerBingo m)
	{
		BingoKind kind = m instanceof BossTaskRollerTeamBingo ? BingoKind.TEAM : BingoKind.RACE;
		BossTaskRollerBingo last = lastCards.get(kind);
		if (!party.isMe(m.getMemberId()) && isValid(m)
			&& (last == null || isLater(m.getId(), m.getStartedAt(), last.getId(), last.getStartedAt())))
		{
			lastCards.put(kind, m);
			takeCard(kind);
		}
	}

	/** Starts the party's task, unless this player has it already or has a newer one. */
	private void takeTask()
	{
		BossTaskRollerTask m = lastTask;
		if (m == null || !service.getStore().isReady())
		{
			return;
		}
		if (m.getId().equals(service.getGroupId()))
		{
			service.setGroupParty(party.getCode());
		}
		else if (service.getGroupId() == null || !isThisParty(service.getGroupParty())
			|| isLater(m.getId(), m.getRolledAt(), service.getGroupId(), service.getGroupAt()))
		{
			Task t = task(m.getBoss(), m.getGoal(), m.getAmount());
			startTask(m.getId(), m.getRolledAt(), t);
			newTask = true;
			onNews.accept("New group task: " + service.describe(t));
		}
	}

	private void takeCard(BingoKind kind)
	{
		BossTaskRollerBingo m = lastCards.get(kind);
		if (m == null || !service.getStore().isReady())
		{
			return;
		}
		Bingo mine = service.getBingo(kind);
		if (mine != null && m.getId().equals(mine.getId()))
		{
			mine.setParty(party.getCode());
			service.save();
		}
		else if (mine == null || !isThisParty(mine.getParty())
			|| isLater(m.getId(), m.getStartedAt(), mine.getId(), mine.getStartedAt()))
		{
			Bingo b = new Bingo();
			b.setSize(m.getSize());
			b.setStartedAt(m.getStartedAt());
			m.getSquares().forEach(s -> b.getCells().add(task(s.getBoss(), s.getGoal(), s.getAmount())));
			startCard(kind, m.getId(), b);
			sendCardProgress(kind);
			newCard = true;
			onNews.accept(kind == BingoKind.TEAM ? "New team bingo card!" : "New group bingo race!");
		}
	}

	private static Task task(String boss, GoalType goal, int amount)
	{
		Task t = new Task();
		t.setBossId(boss);
		t.setGoal(goal);
		t.setAmount(amount);
		t.setRolledAt(System.currentTimeMillis());
		return t;
	}

	void onProgress(BossTaskRollerProgress m)
	{
		if (party.isMe(m.getMemberId()) || !isValidId(m.getId()))
		{
			return;
		}
		BossTaskRollerProgress old = members.put(m.getMemberId(), m);
		if (service.getGroup() != null && m.getId().equals(service.getGroupId()) && m.isComplete()
			&& old != null && old.getId().equals(m.getId()) && !old.isComplete())
		{
			onNews.accept(newsName(m.getMemberId()) + " finished the group task.");
		}
	}

	void onRaceProgress(BossTaskRollerBingoProgress m)
	{
		if (party.isMe(m.getMemberId()) || !isValidId(m.getId()))
		{
			return;
		}
		BossTaskRollerBingoProgress old = racers.put(m.getMemberId(), m);
		Bingo race = service.getRace();
		if (race == null || !m.getId().equals(race.getId()) || old == null || !old.getId().equals(m.getId()))
		{
			return;
		}
		Standing was = standing(race, old);
		Standing now = standing(race, m);
		if (was.getCardAt() == 0 && now.getCardAt() > 0)
		{
			onNews.accept(newsName(m.getMemberId()) + " finished the whole bingo card!");
		}
		else if (was.getLineAt() == 0 && now.getLineAt() > 0)
		{
			onNews.accept(newsName(m.getMemberId()) + " has a bingo line in the group race!");
		}
	}

	void onShare(BossTaskRollerShare m)
	{
		if (party.isMe(m.getMemberId()) || !isValidId(m.getId()) || !isValidId(m.getPlayer())
			|| m.getVersion() <= 0 || m.getVersion() > MAX_VERSION || m.getParts() == null)
		{
			return;
		}
		if (m.isOwn())
		{
			teamMembers.put(m.getMemberId(), m.getPlayer());
		}
		BossTaskRollerShare last = lastShares.get(m.getPlayer());
		if (last == null ? lastShares.size() < MAX_PLAYERS : !last.getId().equals(m.getId()) || last.getVersion() < m.getVersion())
		{
			lastShares.put(m.getPlayer(), m);
			takeShare(m);
		}
	}

	/** Adds what another player did to the team card. */
	private void takeShare(BossTaskRollerShare m)
	{
		Bingo b = service.getTeam();
		if (b == null || !m.getId().equals(b.getId()) || !service.getStore().isReady())
		{
			return;
		}
		Share old = b.getShares().get(m.getPlayer());
		if (old != null && old.getVersion() >= m.getVersion() || old == null && b.getShares().size() >= MAX_PLAYERS)
		{
			return;
		}
		if (m.getPlayer().equals(b.getPlayer()))
		{
			// The party knows something newer, so this save is an old one. Go on from there
			old.setVersion(m.getVersion() + 1);
			service.save();
			sendCardProgress(BingoKind.TEAM);
			return;
		}
		int squares = b.getSquares();
		int lines = b.getLines();
		Share share = new Share(cleanName(m.getName()), m.getVersion(), cleanParts(b, m.getParts()));
		b.getShares().put(m.getPlayer(), share);
		b.addOthers();
		service.save();
		int now = b.getSquares() & ~squares;
		if (old == null || now == 0)
		{
			return;
		}
		Task done = b.getCells().get(Integer.numberOfTrailingZeros(now));
		onNews.accept(b.isComplete() ? "Team bingo! Your whole card is done."
			: b.getLines() > lines ? share.getName() + " finished a bingo line for the team!"
			: share.getName() + " finished a team square: " + service.describe(done));
	}

	// ---------- checking

	private List<Share.Part> cleanParts(Bingo b, List<Share.Part> parts)
	{
		Map<Integer, Share.Part> clean = new LinkedHashMap<>();
		for (Share.Part p : parts)
		{
			if (p == null || p.getSquare() < 0 || p.getSquare() >= b.getCells().size())
			{
				continue;
			}
			Boss boss = service.boss(b.getCells().get(p.getSquare()));
			clean.put(p.getSquare(), new Share.Part(p.getSquare(), Math.max(-MAX_KILLS, Math.min(MAX_KILLS, p.getKills())),
				Math.max(0, Math.min(MAX_VALUE, p.getValue())),
				p.getUnique() != null && boss.isUnique(p.getUnique()) ? p.getUnique() : null));
		}
		return new ArrayList<>(clean.values());
	}

	/** Names can end up in the chat box, which reads tags. */
	private static String cleanName(@Nullable String name)
	{
		String s = name == null || name.contains("@") ? "" : name.replaceAll("[<>]", "").trim();
		return s.isEmpty() ? "Friend" : s.substring(0, Math.min(MAX_NAME, s.length()));
	}

	private String newsName(long memberId)
	{
		return cleanName(party.getName(memberId));
	}

	/** Everyone has to pick the same one when two are rolled at once, so the id settles a tie. */
	private static boolean isLater(String id, long at, String otherId, long otherAt)
	{
		return at > otherAt || at == otherAt && id.compareTo(otherId) > 0;
	}

	private boolean isValid(BossTaskRollerTask m)
	{
		return isValidId(m.getId()) && isValidTime(m.getRolledAt()) && isValid(m.getBoss(), m.getGoal(), m.getAmount());
	}

	private boolean isValid(BossTaskRollerBingo m)
	{
		return isValidId(m.getId()) && isValidTime(m.getStartedAt()) && (m.getSize() == 3 || m.getSize() == 5)
			&& m.getSquares() != null && m.getSquares().size() == m.getSize() * m.getSize()
			&& m.getSquares().stream().allMatch(s -> s != null && s.getGoal() != GoalType.TIME
				&& isValid(s.getBoss(), s.getGoal(), s.getAmount()));
	}

	private boolean isValid(String boss, GoalType goal, int amount)
	{
		Boss b = boss == null ? null : service.findBoss(boss);
		return b != null && goal != null && b.supports(goal) && amount > 0 && amount <= MAX_AMOUNT;
	}

	private static boolean isValidId(String id)
	{
		return id != null && id.length() == 36;
	}

	private static boolean isValidTime(long at)
	{
		return at >= 0 && at < System.currentTimeMillis() + DAY;
	}

	// ---------- showing

	/** The other members on the current group task. */
	List<Member> getMembers()
	{
		return members.entrySet().stream()
			.filter(e -> e.getValue().getId().equals(service.getGroupId()))
			.map(e -> new Member(e.getKey(), party.getName(e.getKey()), e.getValue()))
			.collect(Collectors.toList());
	}

	/** Whether the group has begun and someone, maybe this player, is not done. */
	boolean isTaskOpen()
	{
		Task t = service.getGroup();
		List<BossTaskRollerProgress> others = getMembers().stream().map(Member::getProgress).collect(Collectors.toList());
		return t != null && (t.isStarted() || others.stream().anyMatch(m -> m.getKills() > 0 || m.getElapsed() > 0 || m.getValue() > 0))
			&& (!t.isComplete() || others.stream().anyMatch(m -> !m.isComplete()));
	}

	/** Whether there is something to lose on a card, for this player or, in a race, for anyone. */
	boolean isCardOpen(BingoKind kind)
	{
		Bingo b = service.getBingo(kind);
		if (b == null)
		{
			return false;
		}
		if (kind == BingoKind.RACE && party.isInParty())
		{
			List<Standing> all = getStandings();
			return (b.isStarted() || all.stream().anyMatch(s -> s.getDone() > 0)) && all.stream().noneMatch(s -> s.getCardAt() > 0);
		}
		return b.isStarted() && !b.isComplete();
	}

	/** Everyone in the race, the leader first. */
	List<Standing> getStandings()
	{
		List<Standing> list = new ArrayList<>();
		Bingo b = service.getRace();
		if (b == null)
		{
			return list;
		}
		list.add(new Standing(0, "You", true, b.getSquares(), b.getLines(), b.getLineAt(), b.getCardAt(), kills(b)));
		if (party.isInParty())
		{
			racers.values().stream().filter(m -> m.getId().equals(b.getId())).forEach(m -> list.add(standing(b, m)));
		}
		list.sort(Comparator.comparingLong((Standing s) -> s.getCardAt() > 0 ? s.getCardAt() : Long.MAX_VALUE)
			.thenComparing(Comparator.comparingInt(Standing::getDone).reversed())
			.thenComparing(Comparator.comparingInt(Standing::getLines).reversed())
			.thenComparingLong(s -> s.getLineAt() > 0 ? s.getLineAt() : Long.MAX_VALUE));
		return list;
	}

	/** Who had the first line, or null. */
	@Nullable
	static Standing firstLine(List<Standing> standings)
	{
		return standings.stream().filter(s -> s.getLineAt() > 0).min(Comparator.comparingLong(Standing::getLineAt)).orElse(null);
	}

	private Standing standing(Bingo race, BossTaskRollerBingoProgress m)
	{
		int all = (1 << race.getCells().size()) - 1;
		int squares = m.getSquares() & all;
		int lines = Bingo.lines(race.getSize(), squares);
		// The squares decide, the times only say when
		return new Standing(m.getMemberId(), party.getName(m.getMemberId()), false, squares, lines,
			lines == 0 ? 0 : Math.max(1, m.getLineAt()), squares != all ? 0 : Math.max(1, m.getCardAt()), m.getKills());
	}

	/** How far a member is, in this player's own words. */
	String describe(BossTaskRollerProgress m)
	{
		Task t = new Task();
		Task mine = service.getGroup();
		t.setGoal(mine.getGoal());
		t.setAmount(mine.getAmount());
		t.setManual(Math.max(0, Math.min(MAX_KILLS, m.getKills())));
		t.setElapsed(Math.max(0, m.getElapsed()));
		t.getDrops().add(new Drop(0, "", 1, Math.max(0, m.getValue())));
		if (t.getGoal() == GoalType.UNIQUE && m.isComplete())
		{
			return "Got one! " + Task.kills(t.getKills());
		}
		return t.status();
	}
}
