package com.bosstaskroller;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
import lombok.Getter;
import lombok.Setter;
import lombok.Value;

/**
 * Gives everyone in the RuneLite party the same task and the same bingo card. Everyone completes their own copy.
 * Use it on the Swing thread only. Messages come from other players, so they are checked before use.
 */
class GroupService
{
	private static final int MAX_AMOUNT = 2_000_000_000;
	private static final long DAY = 24 * 60 * Task.MINUTE;

	private final TaskService service;
	@Getter
	private final PartyLink party;
	private final Map<Long, BossTaskRollerProgress> members = new LinkedHashMap<>();
	private final Map<Long, BossTaskRollerBingoProgress> racers = new LinkedHashMap<>();
	/** The newest of this party, kept for when an account logs in. */
	private BossTaskRollerTask lastTask;
	private BossTaskRollerBingo lastRace;
	/** Whether something arrived that the player has not looked at yet. */
	@Getter
	@Setter
	private boolean newTask;
	@Getter
	@Setter
	private boolean newRace;
	/** Told what the others do. */
	@Setter
	private Consumer<String> onNews = s -> { };

	/** How far one player is in the race. */
	@Value
	static class Standing
	{
		String name;
		boolean me;
		int squares;
		int lines;
		long lineAt;
		long cardAt;

		int getDone()
		{
			return Integer.bitCount(squares);
		}

		boolean has(int square)
		{
			return (squares >> square & 1) == 1;
		}
	}

	GroupService(TaskService service, PartyLink party)
	{
		this.service = service;
		this.party = party;
	}

	// ---------- rolling

	/** Rolls a task for everyone in the party. */
	boolean roll()
	{
		Task t = party.isInParty() ? service.createTask(service.getGroup()) : null;
		if (t == null)
		{
			return false;
		}
		startTask(UUID.randomUUID().toString(), next(service.getGroupAt(), service.getGroupParty()), t);
		sendTask();
		return true;
	}

	/** Makes a bingo card for everyone in the party. */
	boolean rollRace(int size)
	{
		Bingo b = party.isInParty() ? service.createBingo(size) : null;
		if (b == null)
		{
			return false;
		}
		Bingo old = service.getRace();
		b.setStartedAt(old == null ? System.currentTimeMillis() : next(old.getStartedAt(), old.getParty()));
		startRace(UUID.randomUUID().toString(), b);
		sendRace();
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

	private void startRace(String id, Bingo b)
	{
		b.setId(id);
		b.setParty(party.getCode());
		b.getCells().forEach(t -> t.setGroup(true));
		service.setRace(b);
		sendRaceProgress();
	}

	// ---------- sending

	private boolean isThisParty(@Nullable String code)
	{
		return Objects.equals(code, party.getCode());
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

	private void sendRace()
	{
		Bingo b = service.getRace();
		if (b != null && party.isInParty() && isThisParty(b.getParty()))
		{
			lastRace = new BossTaskRollerBingo(b.getId(), b.getStartedAt(), b.getSize(), b.getCells().stream()
				.map(t -> new BossTaskRollerBingo.Square(t.getBossId(), t.getGoal(), t.getAmount())).collect(Collectors.toList()));
			party.send(lastRace);
		}
	}

	void sendProgress()
	{
		Task t = service.getGroup();
		if (t != null && party.isInParty())
		{
			party.send(new BossTaskRollerProgress(service.getGroupId(), t.getKills(), t.getTotalValue(), t.getElapsed(), t.isComplete()));
		}
	}

	void sendRaceProgress()
	{
		Bingo b = service.getRace();
		if (b != null && party.isInParty())
		{
			party.send(new BossTaskRollerBingoProgress(b.getId(), b.getSquares(), b.getLineAt(), b.getCardAt()));
		}
	}

	// ---------- receiving

	/** Someone, maybe this player, just joined and needs to hear what the group is doing. */
	void onJoin()
	{
		sendTask();
		sendProgress();
		sendRace();
		sendRaceProgress();
	}

	/** Another account logged in. It may have missed what the group is doing. */
	void onAccount()
	{
		takeTask();
		takeRace();
		onJoin();
	}

	void onLeave(long memberId)
	{
		members.remove(memberId);
		racers.remove(memberId);
	}

	void onPartyChanged()
	{
		members.clear();
		racers.clear();
		lastTask = null;
		lastRace = null;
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

	void onRace(BossTaskRollerBingo m)
	{
		if (!party.isMe(m.getMemberId()) && isValid(m)
			&& (lastRace == null || isLater(m.getId(), m.getStartedAt(), lastRace.getId(), lastRace.getStartedAt())))
		{
			lastRace = m;
			takeRace();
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

	private void takeRace()
	{
		BossTaskRollerBingo m = lastRace;
		if (m == null || !service.getStore().isReady())
		{
			return;
		}
		Bingo mine = service.getRace();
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
			startRace(m.getId(), b);
			newRace = true;
			onNews.accept("New group bingo race!");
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
		Standing was = standing("", race, old);
		Standing now = standing("", race, m);
		if (was.getCardAt() == 0 && now.getCardAt() > 0)
		{
			onNews.accept(newsName(m.getMemberId()) + " finished the whole bingo card!");
		}
		else if (was.getLineAt() == 0 && now.getLineAt() > 0)
		{
			onNews.accept(newsName(m.getMemberId()) + " has a bingo line in the group race!");
		}
	}

	/** Notifications can end up in the chat box, which reads tags. */
	private String newsName(long memberId)
	{
		return party.getName(memberId).replaceAll("[<>]", "");
	}

	// ---------- showing

	/** Progress of the other members on the current group task. */
	Map<String, BossTaskRollerProgress> getMembers()
	{
		return members.entrySet().stream()
			.filter(e -> e.getValue().getId().equals(service.getGroupId()))
			.collect(Collectors.toMap(e -> party.getName(e.getKey()), Map.Entry::getValue, (a, b) -> a, LinkedHashMap::new));
	}

	/** Whether the group has begun and someone, maybe this player, is not done. */
	boolean isTaskOpen()
	{
		Task t = service.getGroup();
		Collection<BossTaskRollerProgress> others = getMembers().values();
		return t != null && (t.isStarted() || others.stream().anyMatch(m -> m.getKills() > 0 || m.getElapsed() > 0 || m.getValue() > 0))
			&& (!t.isComplete() || others.stream().anyMatch(m -> !m.isComplete()));
	}

	/** Whether someone has squares but nobody has the whole card. */
	boolean isRaceOpen()
	{
		Bingo b = service.getRace();
		return b != null && (b.isStarted() || getStandings().stream().anyMatch(s -> s.getDone() > 0))
			&& getStandings().stream().noneMatch(s -> s.getCardAt() > 0);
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
		list.add(new Standing("You", true, b.getSquares(), b.getLines(), b.getLineAt(), b.getCardAt()));
		if (party.isInParty())
		{
			racers.forEach((id, m) ->
			{
				if (m.getId().equals(b.getId()))
				{
					list.add(standing(party.getName(id), b, m));
				}
			});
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

	private static Standing standing(String name, Bingo race, BossTaskRollerBingoProgress m)
	{
		int all = (1 << race.getCells().size()) - 1;
		int squares = m.getSquares() & all;
		int lines = Bingo.lines(race.getSize(), squares);
		// The squares decide, the times only say when
		return new Standing(name, false, squares, lines, lines == 0 ? 0 : Math.max(1, m.getLineAt()),
			squares != all ? 0 : Math.max(1, m.getCardAt()));
	}

	/** How far a member is, in this player's own words. */
	String describe(BossTaskRollerProgress m)
	{
		Task t = new Task();
		Task mine = service.getGroup();
		t.setGoal(mine.getGoal());
		t.setAmount(mine.getAmount());
		t.setManual(Math.max(0, Math.min(99_999, m.getKills())));
		t.setElapsed(Math.max(0, m.getElapsed()));
		t.getDrops().add(new Drop(0, "", 1, Math.max(0, m.getValue())));
		if (t.getGoal() == GoalType.UNIQUE && m.isComplete())
		{
			return "Got one! " + Task.kills(t.getKills());
		}
		return t.status();
	}
}
