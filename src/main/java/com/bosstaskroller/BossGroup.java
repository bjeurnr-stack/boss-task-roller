package com.bosstaskroller;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
enum BossGroup
{
	WORLD("Open world"),
	WILD("Wilderness"),
	LAIR("Lairs and instances"),
	SLAYER("Slayer"),
	MINI("Minigames"),
	SKILL("Skilling"),
	RAID("Raids"),
	ROOM("Single raid bosses");

	private final String title;
}
