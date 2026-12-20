package com.bosstaskroller;

import java.util.ArrayList;
import java.util.List;
import lombok.Data;

/** Everything saved per account. New fields need to work when missing, as old saves don't have them. */
@Data
class TaskState
{
	private Task current;
	/** Newest first. */
	private List<Task> finished = new ArrayList<>();
	private Bingo bingo;
	/** This player's copy of the group's task. */
	private Task group;
	/** Same for everyone in the group. Kept when the task is finished, so it isn't handed out again. */
	private String groupId;
	/** When the group's task was rolled, on the roller's clock. */
	private long groupAt;
	/** Code of the party the group's task belongs to. */
	private String groupParty;
	/** This player's copy of the card the group races on. */
	private Bingo race;
	/** The card the team fills in together. */
	private Bingo team;
}
