package com.bosstaskroller;

import java.util.ArrayList;
import java.util.List;
import lombok.Data;

/** A rolled goal and everything that happened on it. New fields need a default, as old saves don't have them. */
@Data
class Task
{
	static final long MINUTE = 60_000;

	private String bossId;
	private GoalType goal = GoalType.KILLS;
	/** Kills, gp or minutes, depending on the goal. Always 1 for a unique. */
	private int amount;
	private long rolledAt;
	private long finishedAt;
	/** Kills seen through kill count messages. */
	private int kcKills;
	private int lastKc = -1;
	/** Which kill count that was, as raid modes have their own. */
	private String lastKcBoss;
	/** Kills seen through loot. */
	private int lootKills;
	/** Correction made with the +1 and -1 buttons. */
	private int manual;
	private List<Drop> drops = new ArrayList<>();
	/** First unique received on a unique goal. */
	private String unique;
	/** Time played on a time goal. */
	private long elapsed;
	private boolean running;
	/** Rolled for the group. */
	private boolean group;
	/** What the others did for it, on a team card. */
	private int otherKills;
	private long otherValue;
	private String otherUnique;

	/**
	 * The two sources back each other up: a team kill may give no loot, and some bosses
	 * have no kill count message. Both see a normal kill, so they are never added together.
	 */
	private int tracked()
	{
		return Math.max(kcKills, lootKills);
	}

	/** This player's part, which a correction can bring below 0 on a team card. */
	int getOwnKills()
	{
		return tracked() + manual;
	}

	int getKills()
	{
		return Math.max(0, getOwnKills() + otherKills);
	}

	/** Progress in the same unit as the amount. */
	long getDone()
	{
		long done;
		switch (goal)
		{
			case UNIQUE:
				done = anyUnique() == null ? 0 : 1;
				break;
			case GP:
				done = getTotalValue();
				break;
			case TIME:
				done = elapsed / MINUTE;
				break;
			default:
				done = getKills();
		}
		return Math.min(amount, done);
	}

	/** Whether there is anything to lose by dropping this task. */
	boolean isStarted()
	{
		return getKills() > 0 || elapsed > 0 || getTotalValue() > 0 || !drops.isEmpty() || otherUnique != null;
	}

	void adjust(int delta)
	{
		int target = Math.max(0, getKills() + delta);
		if (goal == GoalType.KILLS)
		{
			target = Math.max(0, Math.min(amount, Math.min(amount, getKills()) + delta));
		}
		manual = target - tracked() - otherKills;
	}

	boolean isComplete()
	{
		return getDone() >= amount;
	}

	/** A time goal only counts while its clock runs. Others keep collecting drops until moved to the log. */
	boolean isCounting()
	{
		return goal != GoalType.TIME || running;
	}

	/** Value of this player's drops. */
	long getOwnValue()
	{
		return drops.stream().mapToLong(Drop::getValue).sum();
	}

	long getTotalValue()
	{
		return getOwnValue() + otherValue;
	}

	private String anyUnique()
	{
		return unique != null ? unique : otherUnique;
	}

	void addDrop(Drop d)
	{
		for (Drop have : drops)
		{
			if (have.getId() == d.getId())
			{
				have.setQuantity(have.getQuantity() + d.getQuantity());
				have.setValue(have.getValue() + d.getValue());
				return;
			}
		}
		drops.add(new Drop(d.getId(), d.getName(), d.getQuantity(), d.getValue()));
	}

	/** Short progress, such as "4 / 20" or "12:30 left, 8 kills". */
	String status()
	{
		switch (goal)
		{
			case UNIQUE:
				return anyUnique() != null ? anyUnique() : kills(getKills());
			case GP:
				return Boss.shortNumber(getTotalValue()) + " / " + Boss.shortNumber(amount);
			case TIME:
				return (isComplete() ? "Time's up" : clock() + " left") + ", " + kills(getKills());
			default:
				return getDone() + " / " + amount;
		}
	}

	private String clock()
	{
		long s = Math.max(0, amount * MINUTE - elapsed + 999) / 1000;
		return s >= 3600 ? String.format("%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : String.format("%d:%02d", s / 60, s % 60);
	}

	static String kills(int n)
	{
		return n + (n == 1 ? " kill" : " kills");
	}
}
