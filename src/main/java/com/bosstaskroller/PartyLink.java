package com.bosstaskroller;

import javax.annotation.Nullable;
import net.runelite.client.party.messages.PartyMemberMessage;

/** The parts of RuneLite's party that group tasks use. */
interface PartyLink
{
	boolean isInParty();

	@Nullable
	String getCode();

	void create();

	void join(String code);

	void leave();

	void send(PartyMemberMessage message);

	boolean isMe(long memberId);

	/** Name to show for a member, never null. */
	String getName(long memberId);
}
