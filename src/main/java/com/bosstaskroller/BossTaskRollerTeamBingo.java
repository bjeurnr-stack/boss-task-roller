package com.bosstaskroller;

import java.util.List;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/** Tells the party which bingo card the team fills in together. The class name is sent along, so don't rename it. */
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
class BossTaskRollerTeamBingo extends BossTaskRollerBingo
{
	BossTaskRollerTeamBingo(String id, long startedAt, int size, List<Square> squares)
	{
		super(id, startedAt, size, squares);
	}
}
