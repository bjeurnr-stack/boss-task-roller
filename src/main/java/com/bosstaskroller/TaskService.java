package com.bosstaskroller;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

/** The rules of the roller. Not thread safe: use it on the Swing thread only. */
@Slf4j
class TaskService
{
	private static final int MAX_FINISHED = 100;

	private final Map<String, Boss> bosses = new LinkedHashMap<>();
	private final Set<Integer> variantLevels = new HashSet<>();
	private final Gson gson;
	private final TaskStore store;
	private final Random random;
	private final Set<String> excluded = new HashSet<>();
	@Getter
	private final Owners owners;
	private TaskState state = new TaskState();
	/** Told about goals that were reached by playing, not with the buttons. */
	@Setter
	private Consumer<String> onReached = s -> { };

	TaskService(List<Boss> list, Gson gson, TaskStore store, Random random)
	{
		this.gson = gson;
		this.store = store;
		this.random = random;
		owners = new Owners(gson, store);
		for (Boss b : list)
		{
			bosses.put(b.getId(), b);
			if (b.getLevel() > 0)
			{
				variantLevels.add(b.getLevel());
			}
		}
		reload();
	}

	/** Reads the saved data of the account that is now logged in. */
	void reload()
	{
		TaskState loaded = null;
		String json = store.isReady() ? store.loadState() : null;
		if (json != null)
		{
			try
			{
				loaded = gson.fromJson(json, TaskState.class);
			}
			catch (JsonSyntaxException e)
			{
				log.warn("Could not read the saved boss task", e);
			}
		}
		state = loaded == null ? new TaskState() : loaded;
		if (!isKnown(state.getCurrent()))
		{
			state.setCurrent(null);
		}
		if (!isKnown(state.getGroup()))
		{
			state.setGroup(null);
		}
		for (BingoKind kind : BingoKind.values())
		{
			Bingo b = getBingo(kind);
			if (b != null && !b.getCells().stream().allMatch(this::isKnown))
			{
				putBingo(kind, null);
			}
		}
		state.getFinished().removeIf(t -> !isKnown(t));
		// A clock never runs on from an earlier session
		activeTasks().forEach(t -> t.setRunning(false));

		excluded.clear();
		Set<String> saved = store.loadExcluded();
		if (saved != null)
		{
			excluded.addAll(saved);
		}
		else
		{
			// Whole raids are in the roll already
			bosses.values().stream().filter(b -> b.getGroup() == BossGroup.ROOM).forEach(b -> excluded.add(b.getId()));
		}
	}

	private boolean isKnown(@Nullable Task t)
	{
		return t != null && t.getGoal() != null && bosses.containsKey(t.getBossId());
	}

	TaskStore getStore()
	{
		return store;
	}

	List<Boss> getBosses()
	{
		return new ArrayList<>(bosses.values());
	}

	Boss boss(Task t)
	{
		return bosses.get(t.getBossId());
	}

	@Nullable
	Boss findBoss(String id)
	{
		return bosses.get(id);
	}

	String describe(Task t)
	{
		return boss(t).describe(t.getGoal(), t.getAmount());
	}

	@Nullable
	Bingo getBingo()
	{
		return state.getBingo();
	}

	@Nullable
	Task getGroup()
	{
		return state.getGroup();
	}

	@Nullable
	String getGroupId()
	{
		return state.getGroupId();
	}

	long getGroupAt()
	{
		return state.getGroupAt();
	}

	@Nullable
	String getGroupParty()
	{
		return state.getGroupParty();
	}

	/** Starts a group task. The old one goes to the log if anything happened on it. */
	void setGroup(String id, long at, @Nullable String party, Task t)
	{
		if (state.getGroup() != null && state.getGroup().isStarted())
		{
			log(state.getGroup());
		}
		state.setGroupId(id);
		state.setGroupAt(at);
		state.setGroupParty(party);
		state.setGroup(t);
		save();
	}

	void setGroupParty(@Nullable String party)
	{
		state.setGroupParty(party);
		save();
	}

	/** The card the group races on. */
	@Nullable
	Bingo getRace()
	{
		return state.getRace();
	}

	/** The card the team fills in together. */
	@Nullable
	Bingo getTeam()
	{
		return state.getTeam();
	}

	@Nullable
	Bingo getBingo(BingoKind kind)
	{
		return kind == BingoKind.OWN ? state.getBingo() : kind == BingoKind.RACE ? state.getRace() : state.getTeam();
	}

	void setBingo(BingoKind kind, @Nullable Bingo b)
	{
		putBingo(kind, b);
		save();
	}

	private void putBingo(BingoKind kind, @Nullable Bingo b)
	{
		switch (kind)
		{
			case RACE:
				state.setRace(b);
				break;
			case TEAM:
				state.setTeam(b);
				break;
			default:
				state.setBingo(b);
		}
	}

	@Nullable
	Task getCurrent()
	{
		return state.getCurrent();
	}

	List<Task> getFinished()
	{
		return Collections.unmodifiableList(state.getFinished());
	}

	boolean isIncluded(Boss b)
	{
		return !excluded.contains(b.getId());
	}

	void setIncluded(List<Boss> list, boolean on)
	{
		for (Boss b : list)
		{
			if (on)
			{
				excluded.remove(b.getId());
			}
			else
			{
				excluded.add(b.getId());
			}
		}
		store.saveExcluded(excluded);
	}

	/** Replaces the current task. Returns null when nothing can be rolled. */
	@Nullable
	Task roll()
	{
		Task t = createTask(state.getCurrent());
		if (t != null)
		{
			state.setCurrent(t);
			save();
		}
		return t;
	}

	/** Makes a task without saving it, with another boss than the old one if possible. */
	@Nullable
	Task createTask(@Nullable Task old)
	{
		List<Boss> pool = getPool();
		if (old != null && pool.size() > 1)
		{
			pool.removeIf(b -> b.getId().equals(old.getBossId()));
		}
		return pool.isEmpty() || !store.isReady() ? null
			: createTask(pool.get(random.nextInt(pool.size())), store.getGoals());
	}

	private Task createTask(Boss b, Set<GoalType> goals)
	{
		List<GoalType> options = goals.stream().filter(b::supports).collect(Collectors.toList());
		Task t = new Task();
		t.setBossId(b.getId());
		t.setGoal(options.isEmpty() ? GoalType.KILLS : options.get(random.nextInt(options.size())));
		t.setAmount(rollAmount(b, t.getGoal()));
		t.setRolledAt(System.currentTimeMillis());
		return t;
	}

	/** Bosses that can be rolled: switched on, and suited to at least one chosen kind of goal. */
	List<Boss> getPool()
	{
		Set<GoalType> goals = store.getGoals();
		return bosses.values().stream()
			.filter(b -> isIncluded(b) && goals.stream().anyMatch(b::supports))
			.collect(Collectors.toList());
	}

	/** Makes a new card. Each boss is used once, unless there are too few. */
	boolean rollBingo(int size)
	{
		Bingo bingo = createBingo(size);
		if (bingo == null)
		{
			return false;
		}
		state.setBingo(bingo);
		save();
		return true;
	}

	/** Makes a card without saving it, or null when nothing can be rolled. */
	@Nullable
	Bingo createBingo(int size)
	{
		// Time goals have a clock to start, which doesn't work for many at once
		Set<GoalType> goals = EnumSet.noneOf(GoalType.class);
		goals.addAll(store.getGoals());
		goals.remove(GoalType.TIME);
		if (goals.isEmpty())
		{
			goals.add(GoalType.KILLS);
		}
		List<Boss> pool = bosses.values().stream()
			.filter(b -> isIncluded(b) && goals.stream().anyMatch(b::supports)).collect(Collectors.toList());
		if (pool.isEmpty() || !store.isReady())
		{
			return null;
		}
		Bingo bingo = new Bingo();
		bingo.setSize(size);
		bingo.setStartedAt(System.currentTimeMillis());
		Collections.shuffle(pool, random);
		for (int i = 0; i < size * size; i++)
		{
			bingo.getCells().add(createTask(pool.get(i % pool.size()), goals));
		}
		return bingo;
	}

	int rollAmount(Boss b, GoalType goal)
	{
		switch (goal)
		{
			case UNIQUE:
				return 1;
			case GP:
				return round((long) rollKills(b) * b.getGpPerKill());
			case TIME:
				return rollMinutes();
			default:
				return rollKills(b);
		}
	}

	/** To two digits, and at least 100K, so goals read well: 1.3M rather than 1,287,000. */
	private static int round(long gp)
	{
		long step = 10_000;
		while (gp / step >= 100)
		{
			step *= 10;
		}
		return (int) Math.min(2_000_000_000, Math.max(100_000, (gp + step / 2) / step * step));
	}

	private int rollMinutes()
	{
		switch (store.getSize())
		{
			case QUICK:
				return between(15, 30, 5);
			case GRIND:
				return between(90, 180, 30);
			default:
				return between(30, 60, 15);
		}
	}

	private int rollKills(Boss b)
	{
		switch (store.getSize())
		{
			case QUICK:
				return between(b.getMin(), b.getMin() + (b.getMax() - b.getMin()) / 3, b.getStep());
			case GRIND:
				return between(b.getMax(), b.getMax() * 2, b.getStep());
			case CUSTOM:
				int lo = Math.max(1, store.getCustomMin());
				int hi = Math.max(1, store.getCustomMax());
				return between(Math.min(lo, hi), Math.max(lo, hi), 1);
			default:
				return between(b.getMin(), b.getMax(), b.getStep());
		}
	}

	private int between(int lo, int hi, int step)
	{
		return lo + random.nextInt((hi - lo) / step + 1) * step;
	}

	void adjust(Task t, int delta)
	{
		t.adjust(delta);
		save();
	}

	void setRunning(Task t, boolean on)
	{
		t.setRunning(on && !t.isComplete());
		save();
	}

	/** Moves the current task to the log. */
	void finish()
	{
		if (state.getCurrent() != null)
		{
			log(state.getCurrent());
			state.setCurrent(null);
			save();
		}
	}

	/** Moves this player's copy of the group task to the log. */
	void finishGroup()
	{
		if (state.getGroup() != null)
		{
			log(state.getGroup());
			state.setGroup(null);
			save();
		}
	}

	private void log(Task t)
	{
		t.setRunning(false);
		t.setFinishedAt(System.currentTimeMillis());
		state.getFinished().add(0, t);
		while (state.getFinished().size() > MAX_FINISHED)
		{
			state.getFinished().remove(MAX_FINISHED);
		}
	}

	/** Most kills in an earlier time goal of the same length, or 0. */
	int getBest(Task t)
	{
		return state.getFinished().stream()
			.filter(f -> f != t && f.getGoal() == GoalType.TIME && f.isComplete()
				&& f.getBossId().equals(t.getBossId()) && f.getAmount() == t.getAmount())
			.mapToInt(Task::getKills).max().orElse(0);
	}

	boolean canUndoFinish()
	{
		return state.getCurrent() == null && !state.getFinished().isEmpty() && !state.getFinished().get(0).isGroup();
	}

	/** Puts the last finished task back, if there is no current task to lose. */
	void undoFinish()
	{
		if (canUndoFinish())
		{
			state.setCurrent(state.getFinished().remove(0));
			save();
		}
	}

	private boolean matchesLoot(Boss b, String source, int level)
	{
		return b.getLoot().contains(source.toLowerCase())
			&& (b.getLevel() > 0 ? b.getLevel() == level : !variantLevels.contains(level));
	}

	/** Tasks that can still make progress. */
	private List<Task> activeTasks()
	{
		List<Task> list = new ArrayList<>();
		if (state.getCurrent() != null)
		{
			list.add(state.getCurrent());
		}
		if (state.getGroup() != null)
		{
			list.add(state.getGroup());
		}
		for (Bingo b : cards())
		{
			b.getCells().stream().filter(t -> !t.isComplete()).forEach(list::add);
		}
		return list;
	}

	/** The own card, the race and the team's, as far as there are any. */
	private List<Bingo> cards()
	{
		return Stream.of(state.getBingo(), state.getRace(), state.getTeam()).filter(Objects::nonNull).collect(Collectors.toList());
	}

	/** Tasks on different cards can be equal, so this looks for the very same one. */
	private static boolean isOn(@Nullable Bingo b, Task task)
	{
		return b != null && b.getCells().stream().anyMatch(t -> t == task);
	}

	/** Runs an event on every active task and reports the goals it reached. Returns true if any used it. */
	private boolean update(Predicate<Task> event)
	{
		List<Bingo> cards = cards();
		int[] lines = cards.stream().mapToInt(Bingo::getLines).toArray();
		boolean changed = false;
		for (Task t : activeTasks())
		{
			boolean was = t.isComplete();
			if (!event.test(t))
			{
				continue;
			}
			changed = true;
			if (!was && t.isComplete())
			{
				onReached.accept((t == state.getCurrent() ? "Boss task done: " : t == state.getGroup() ? "Group task done: "
					: isOn(state.getTeam(), t) ? "Team square done: " : isOn(state.getRace(), t) ? "Race square done: "
					: "Bingo square done: ") + describe(t));
			}
		}
		for (int i = 0; i < lines.length; i++)
		{
			Bingo b = cards.get(i);
			if (b.getLines() > lines[i])
			{
				onReached.accept((b == state.getRace() ? "Group race: bingo! " : b == state.getTeam() ? "Team bingo! " : "Bingo! ")
					+ (b.isComplete() ? "Your whole card is done." : "You finished a line."));
			}
		}
		return changed;
	}

	/** Adds loot to the tasks it belongs to. Event names start with "event/". */
	boolean onLoot(String source, int level, int kills, List<Drop> items)
	{
		boolean used = update(t ->
		{
			Boss b = boss(t);
			if (!t.isCounting() || !matchesLoot(b, source, level))
			{
				return false;
			}
			if (b.isCountLoot())
			{
				t.setLootKills(t.getLootKills() + Math.max(1, kills));
			}
			for (Drop d : items)
			{
				t.addDrop(d);
				if (t.getGoal() == GoalType.UNIQUE && t.getUnique() == null && b.isUnique(d.getName()))
				{
					t.setUnique(d.getName());
				}
			}
			return true;
		});
		if (used)
		{
			save();
		}
		return used;
	}

	boolean onKillCount(KillCountMessage m)
	{
		boolean used = update(t ->
		{
			if (!t.isCounting() || !boss(t).getKc().contains(m.getBoss())
				|| t.getLastKc() == m.getCount() && (t.getLastKcBoss() == null || t.getLastKcBoss().equals(m.getBoss())))
			{
				return false;
			}
			t.setLastKc(m.getCount());
			t.setLastKcBoss(m.getBoss());
			t.setKcKills(t.getKcKills() + 1);
			return true;
		});
		if (used)
		{
			save();
		}
		return used;
	}

	/** Moves running clocks on. Saves once a minute and at the end, not on every tick. */
	boolean onTime(long millis)
	{
		boolean[] save = {false};
		boolean used = update(t ->
		{
			if (!t.isRunning())
			{
				return false;
			}
			long before = t.getElapsed();
			t.setElapsed(before + millis);
			if (t.isComplete())
			{
				t.setRunning(false);
			}
			save[0] |= t.isComplete() || before / Task.MINUTE != t.getElapsed() / Task.MINUTE;
			return true;
		});
		if (save[0])
		{
			save();
		}
		return used;
	}

	void save()
	{
		for (Bingo b : cards())
		{
			b.updateShare();
			b.updateTimes(System.currentTimeMillis());
		}
		store.saveState(gson.toJson(state));
	}
}
