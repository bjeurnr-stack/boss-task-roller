package com.bosstaskroller;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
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
	private TaskState state = new TaskState();

	TaskService(List<Boss> list, Gson gson, TaskStore store, Random random)
	{
		this.gson = gson;
		this.store = store;
		this.random = random;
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
		if (state.getCurrent() != null && !bosses.containsKey(state.getCurrent().getBossId()))
		{
			state.setCurrent(null);
		}
		state.getFinished().removeIf(t -> !bosses.containsKey(t.getBossId()));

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

	List<Boss> getPool()
	{
		return bosses.values().stream().filter(this::isIncluded).collect(Collectors.toList());
	}

	/** Replaces the current task. Returns null when nothing can be rolled. */
	@Nullable
	Task roll()
	{
		List<Boss> pool = getPool();
		if (pool.isEmpty() || !store.isReady())
		{
			return null;
		}
		Task old = state.getCurrent();
		if (old != null && pool.size() > 1)
		{
			pool.removeIf(b -> b.getId().equals(old.getBossId()));
		}
		Boss b = pool.get(random.nextInt(pool.size()));
		Task t = new Task();
		t.setBossId(b.getId());
		t.setAmount(rollAmount(b));
		t.setRolledAt(System.currentTimeMillis());
		state.setCurrent(t);
		save();
		return t;
	}

	int rollAmount(Boss b)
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

	void adjust(int delta)
	{
		if (state.getCurrent() != null)
		{
			state.getCurrent().adjust(delta);
			save();
		}
	}

	void finish()
	{
		Task t = state.getCurrent();
		if (t == null)
		{
			return;
		}
		t.setFinishedAt(System.currentTimeMillis());
		state.getFinished().add(0, t);
		while (state.getFinished().size() > MAX_FINISHED)
		{
			state.getFinished().remove(MAX_FINISHED);
		}
		state.setCurrent(null);
		save();
	}

	/** Puts the last finished task back, if there is no current task to lose. */
	void undoFinish()
	{
		if (state.getCurrent() == null && !state.getFinished().isEmpty())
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

	/**
	 * Adds loot to the current task. Event names start with "event/".
	 * Returns true if the loot was for the current task.
	 */
	boolean onLoot(String source, int level, int kills, List<Drop> items)
	{
		Task t = state.getCurrent();
		if (t == null || !matchesLoot(boss(t), source, level))
		{
			return false;
		}
		if (boss(t).isCountLoot())
		{
			t.setLootKills(t.getLootKills() + Math.max(1, kills));
		}
		items.forEach(t::addDrop);
		save();
		return true;
	}

	/** Returns true if the kill was for the current task. */
	boolean onKillCount(KillCountMessage m)
	{
		Task t = state.getCurrent();
		if (t == null || !boss(t).getKc().contains(m.getBoss()) || t.getLastKc() == m.getCount())
		{
			return false;
		}
		t.setLastKc(m.getCount());
		t.setKcKills(t.getKcKills() + 1);
		save();
		return true;
	}

	private void save()
	{
		store.saveState(gson.toJson(state));
	}
}
