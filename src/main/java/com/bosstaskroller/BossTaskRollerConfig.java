package com.bosstaskroller;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Notification;
import net.runelite.client.config.Range;

@ConfigGroup(BossTaskRollerConfig.GROUP)
public interface BossTaskRollerConfig extends Config
{
	String GROUP = "boss-task-roller";
	String TASK_SIZE = "taskSize";

	@ConfigSection(
		name = "Kinds of goals",
		description = "What a task can ask for",
		position = 10
	)
	String GOALS = "goals";

	@ConfigItem(
		keyName = "goalKills",
		name = "Kills",
		description = "Kill a boss a number of times",
		position = 11,
		section = GOALS
	)
	default boolean goalKills()
	{
		return true;
	}

	@ConfigItem(
		keyName = "goalUnique",
		name = "Drops",
		description = "Get any unique drop from a boss",
		position = 12,
		section = GOALS
	)
	default boolean goalUnique()
	{
		return true;
	}

	@ConfigItem(
		keyName = "goalGp",
		name = "Loot value",
		description = "Make an amount of gp from a boss",
		position = 13,
		section = GOALS
	)
	default boolean goalGp()
	{
		return true;
	}

	@ConfigItem(
		keyName = "goalTime",
		name = "Time",
		description = "Get as many kills as you can before the time is up",
		position = 14,
		section = GOALS
	)
	default boolean goalTime()
	{
		return true;
	}

	@ConfigItem(
		keyName = TASK_SIZE,
		name = "Task size",
		description = "Quick, Normal and Grind fit the number to each boss. Custom uses the range below for every boss.",
		position = 1
	)
	default TaskSize taskSize()
	{
		return TaskSize.NORMAL;
	}

	@Range(min = 1, max = 9999)
	@ConfigItem(
		keyName = "customMin",
		name = "Custom: at least",
		description = "Smallest number of kills when the task size is Custom",
		position = 2
	)
	default int customMin()
	{
		return 5;
	}

	@Range(min = 1, max = 9999)
	@ConfigItem(
		keyName = "customMax",
		name = "Custom: at most",
		description = "Largest number of kills when the task size is Custom",
		position = 3
	)
	default int customMax()
	{
		return 50;
	}

	@ConfigItem(
		keyName = "showOverlay",
		name = "Show task on screen",
		description = "Show the boss and your progress in a small box over the game",
		position = 4
	)
	default boolean showOverlay()
	{
		return true;
	}

	@ConfigItem(
		keyName = "notifyDone",
		name = "Notify when done",
		description = "Send a notification when you reach a goal, or finish a bingo square or line",
		position = 5
	)
	default Notification notifyDone()
	{
		return Notification.ON;
	}

	@ConfigItem(
		keyName = "notifyGroup",
		name = "Notify about the group",
		description = "Send a notification when your party gets a new task or card, and when someone finishes a task, a team square or a bingo line",
		position = 6
	)
	default Notification notifyGroup()
	{
		return Notification.ON;
	}
}
