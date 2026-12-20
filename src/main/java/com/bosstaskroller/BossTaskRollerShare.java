package com.bosstaskroller;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.Value;
import lombok.experimental.NonFinal;
import net.runelite.client.party.messages.PartyMemberMessage;

/** What one player did for the team's card. Also sent on behalf of players who are away. The class name is sent along, so don't rename it. */
@Value
@NonFinal
@NoArgsConstructor(force = true)
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
class BossTaskRollerShare extends PartyMemberMessage
{
	/** Of the card. */
	String id;
	String player;
	String name;
	/** Goes up with every change, so the newest is known. */
	long version;
	List<Share.Part> parts;
	/** Whether it is the sender's own. */
	boolean own;
}
