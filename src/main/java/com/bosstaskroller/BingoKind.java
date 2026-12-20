package com.bosstaskroller;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** The three cards a player can have at the same time. */
@Getter
@RequiredArgsConstructor
enum BingoKind
{
	OWN("My card", "Only for you"),
	TEAM("Team", "One card that your party fills in together"),
	RACE("Race", "Everyone in your party fills in their own copy of the same card");

	private final String title;
	private final String help;
}
