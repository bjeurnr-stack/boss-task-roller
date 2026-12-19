package com.bosstaskroller;

import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.Value;
import lombok.experimental.NonFinal;
import net.runelite.client.party.messages.PartyMemberMessage;

/** Tells the party which task the group is doing. The class name is sent along, so don't rename it. */
@Value
@NonFinal
@NoArgsConstructor(force = true)
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
class BossTaskRollerTask extends PartyMemberMessage
{
	String id;
	String boss;
	GoalType goal;
	int amount;
}
