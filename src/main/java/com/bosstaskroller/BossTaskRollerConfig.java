package com.bosstaskroller;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.Notification;
import net.runelite.client.config.Range;

@ConfigGroup(BossTaskRollerConfig.GROUP)
public interface BossTaskRollerConfig extends Config
{
	String GROUP = "boss-task-roller";
	String TASK_SIZE = "taskSize";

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
		description = "Send a notification when you reach the number of kills",
		position = 5
	)
	default Notification notifyDone()
	{
		return Notification.ON;
	}
}
