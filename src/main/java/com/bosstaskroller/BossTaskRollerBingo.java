package com.bosstaskroller;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.Value;
import lombok.experimental.NonFinal;
import net.runelite.client.party.messages.PartyMemberMessage;

/** Tells the party which bingo card the group is racing on. The class name is sent along, so don't rename it. */
@Value
@NonFinal
@NoArgsConstructor(force = true)
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
class BossTaskRollerBingo extends PartyMemberMessage
{
	String id;
	long startedAt;
	int size;
	/** Row by row. */
	List<Square> squares;

	@Value
	@NoArgsConstructor(force = true)
	@AllArgsConstructor
	static class Square
	{
		String boss;
		GoalType goal;
		int amount;
	}
}
