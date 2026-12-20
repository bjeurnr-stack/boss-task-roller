package com.bosstaskroller;

import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.Value;
import lombok.experimental.NonFinal;
import net.runelite.client.party.messages.PartyMemberMessage;

/** Tells the party which squares this player has. The class name is sent along, so don't rename it. */
@Value
@NonFinal
@NoArgsConstructor(force = true)
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
class BossTaskRollerBingoProgress extends PartyMemberMessage
{
	String id;
	/** One bit for each finished square. */
	int squares;
	/** When the first line and the whole card were done, or 0. */
	long lineAt;
	long cardAt;
	/** Kills on each square, or null from version 1.2. */
	int[] kills;
}
