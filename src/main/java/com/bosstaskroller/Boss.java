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

	String describe(int amount)
	{
		String n = name.startsWith("The ") ? name.substring(4) : name;
		if (amount == 1 && (n.endsWith(" chests") || n.endsWith(" spawns")))
		{
			n = n.substring(0, n.length() - 1);
		}
		return verb + " " + amount + " " + n;
	}

	boolean isTracked()
	{
		return countLoot || !kc.isEmpty();
	}
}
