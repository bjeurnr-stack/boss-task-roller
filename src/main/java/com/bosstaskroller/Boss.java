package com.bosstaskroller;

import java.util.List;
import lombok.Value;

/** One entry of bosses.json. */
@Value
class Boss
{
	String id;
	String name;
	BossGroup group;
	String where;
	String verb;
	int min;
	int max;
	int step;
	/** Loot Tracker names that belong to this boss, lower case; events start with "event/". */
	List<String> loot;
	/** Names used in the game's kill count messages, lower case. */
	List<String> kc;
	/** Whether one loot entry means one kill. */
	boolean countLoot;
	/** Combat level that marks this variant (awakened and demonic bosses), or 0. */
	int level;

	/** Unique drops, lower case and without endings such as "(uncharged)". */
	List<String> uniques;
	/** Roughly what a kill is worth, to size gp goals. 0 if gp goals don't suit this boss. */
	int gpPerKill;

	/** Whether this kind of goal can be rolled for this boss. */
	boolean supports(GoalType goal)
	{
		switch (goal)
		{
			case UNIQUE:
				return !uniques.isEmpty();
			case GP:
				return gpPerKill > 0;
			case TIME:
				// Not for raids and bosses that take too long to get several kills
				return isTracked() && max >= 20;
			default:
				return true;
		}
	}

	boolean isUnique(String item)
	{
		return uniques.contains(item.toLowerCase().replaceAll("\\s*\\([^)]*\\)$", ""));
	}

	String describe(GoalType goal, int amount)
	{
		String n = name.startsWith("The ") ? name.substring(4) : name;
		switch (goal)
		{
			case UNIQUE:
				return "Get a unique from " + n;
			case GP:
				return "Make " + shortNumber(amount) + " gp from " + n;
			case TIME:
				return verb + " as many " + n + " as you can in " + amount + " min";
			default:
				if (amount == 1 && (n.endsWith(" chests") || n.endsWith(" spawns")))
				{
					n = n.substring(0, n.length() - 1);
				}
				return verb + " " + amount + " " + n;
		}
	}

	static String shortNumber(long v)
	{
		if (v >= 1_000_000)
		{
			return trim(v / 10_000 / 100.0) + "M";
		}
		return v >= 10_000 ? v / 1000 + "K" : Long.toString(v);
	}

	private static String trim(double d)
	{
		return d == (long) d ? Long.toString((long) d) : Double.toString(d);
	}

	boolean isTracked()
	{
		return countLoot || !kc.isEmpty();
	}
}
