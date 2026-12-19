package com.bosstaskroller;

import java.util.ArrayList;
import java.util.List;
import lombok.Data;

@Data
class Task
{
	private String bossId;
	private int amount;
	private long rolledAt;
	private long finishedAt;
	/** Kills seen through kill count messages. */
	private int kcKills;
	private int lastKc = -1;
	/** Kills seen through loot. */
	private int lootKills;
	/** Correction made with the +1 and -1 buttons. */
	private int manual;
	private List<Drop> drops = new ArrayList<>();

	/**
	 * The two sources back each other up: a team kill may give no loot, and some bosses
	 * have no kill count message. Both see a normal kill, so they are never added together.
	 */
	private int tracked()
	{
		return Math.max(kcKills, lootKills);
	}

	int getDone()
	{
		return Math.max(0, Math.min(amount, tracked() + manual));
	}

	void adjust(int delta)
	{
		int target = Math.max(0, Math.min(amount, getDone() + delta));
		manual = target - tracked();
	}

	boolean isComplete()
	{
		return getDone() >= amount;
	}

	long getTotalValue()
	{
		return drops.stream().mapToLong(Drop::getValue).sum();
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
}
