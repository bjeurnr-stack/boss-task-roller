package com.bosstaskroller;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
enum GoalType
{
	KILLS("Kills", "Kill a boss a number of times"),
	UNIQUE("Drops", "Get any unique drop from a boss"),
	GP("Loot value", "Make an amount of gp from a boss"),
	TIME("Time", "Get as many kills as you can before the time is up");

	private final String title;
	private final String help;
}
