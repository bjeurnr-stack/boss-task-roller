package com.bosstaskroller;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
class FakeStore implements TaskStore
{
	private boolean ready = true;
	private String state;
	private Set<String> excluded;
	private String owners;
	private TaskSize size = TaskSize.NORMAL;
	private Set<GoalType> goals = EnumSet.of(GoalType.KILLS);
	// The wrong way round on purpose
	private int customMin = 50;
	private int customMax = 5;

	@Override
	public void setGoal(GoalType goal, boolean on)
	{
		if (on)
		{
			goals.add(goal);
		}
		else
		{
			goals.remove(goal);
		}
	}

	@Override
	public String loadState()
	{
		return state;
	}

	@Override
	public void saveState(String json)
	{
		state = json;
	}

	@Override
	public Set<String> loadExcluded()
	{
		return excluded;
	}

	@Override
	public void saveExcluded(Set<String> ids)
	{
		excluded = new HashSet<>(ids);
	}

	@Override
	public String loadOwners()
	{
		return owners;
	}

	@Override
	public void saveOwners(String json)
	{
		owners = json;
	}
}
