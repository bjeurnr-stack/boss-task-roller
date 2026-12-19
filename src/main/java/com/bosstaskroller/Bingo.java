package com.bosstaskroller;

import java.util.ArrayList;
import java.util.List;
import lombok.Data;

/** A square card of tasks that all count at the same time. New fields need a default, as old saves don't have them. */
@Data
class Bingo
{
	private int size;
	private long startedAt;
	/** Row by row. */
	private List<Task> cells = new ArrayList<>();
	/** When the first line and the whole card were done, or 0. */
	private long lineAt;
	private long cardAt;
	/** Same for everyone in a race, null on an own card. */
	private String id;
	/** Code of the party that races on this card. */
	private String party;

	int getDone()
	{
		return Integer.bitCount(getSquares());
	}

	/** One bit for each finished square. */
	int getSquares()
	{
		int bits = 0;
		for (int i = 0; i < cells.size(); i++)
		{
			bits |= cells.get(i).isComplete() ? 1 << i : 0;
		}
		return bits;
	}

	boolean isComplete()
	{
		return getDone() == cells.size();
	}

	boolean isStarted()
	{
		return cells.stream().anyMatch(Task::isStarted);
	}

	int getLines()
	{
		return lines(size, getSquares());
	}

	/** Keeps the finish times right, also when a kill is taken back. */
	void updateTimes(long now)
	{
		lineAt = getLines() == 0 ? 0 : lineAt == 0 ? now : lineAt;
		cardAt = !isComplete() ? 0 : cardAt == 0 ? now : cardAt;
	}

	/** Finished rows, columns and diagonals. */
	static int lines(int size, int squares)
	{
		int lines = 0;
		for (int i = 0; i < size; i++)
		{
			lines += line(size, squares, i * size, 1) + line(size, squares, i, size);
		}
		return lines + line(size, squares, 0, size + 1) + line(size, squares, size - 1, size - 1);
	}

	private static int line(int size, int squares, int start, int step)
	{
		for (int i = 0; i < size; i++)
		{
			if ((squares >> start + i * step & 1) == 0)
			{
				return 0;
			}
		}
		return 1;
	}
}
