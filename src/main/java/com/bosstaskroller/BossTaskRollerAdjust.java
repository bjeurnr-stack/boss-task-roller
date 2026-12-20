package com.bosstaskroller;

import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.Value;
import lombok.experimental.NonFinal;
import net.runelite.client.party.messages.PartyMemberMessage;

/** The owner corrects the kills of one member. The class name is sent along, so don't rename it. */
@Value
@NonFinal
@NoArgsConstructor(force = true)
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
class BossTaskRollerAdjust extends PartyMemberMessage
{
	/** Of the task or the bingo card. */
	String id;
	/** Whose kills. */
	long member;
	/** On a card, or -1 for the group task. */
	int square;
	int delta;
}
