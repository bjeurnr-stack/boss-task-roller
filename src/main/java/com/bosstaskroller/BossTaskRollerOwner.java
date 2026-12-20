package com.bosstaskroller;

import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.Value;
import lombok.experimental.NonFinal;
import net.runelite.client.party.messages.PartyMemberMessage;

/** Tells the party who the owner is. Everyone passes it on, so it is known while the owner is away. The class name is sent along, so don't rename it. */
@Value
@NonFinal
@NoArgsConstructor(force = true)
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
class BossTaskRollerOwner extends PartyMemberMessage
{
	/** Made up when the party got its owner. */
	String id;
	long since;
	String name;
	/** Whether the sender is the owner. */
	boolean me;
}
