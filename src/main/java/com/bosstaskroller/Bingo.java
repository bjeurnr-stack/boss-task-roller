package com.bosstaskroller;

import java.util.ArrayList;
import java.util.List;
import lombok.Data;

/** A square card of tasks that all count at the same time. */
@Data
class Bingo
{
	private int size;
	private long startedAt;
	/** Row by row. */
	private List<Task> cells = new ArrayList<>();

	int getDone()
	{
		return (int) cells.stream().filter(Task::isComplete).count();
	}

	boolean isComplete()
	{
		return getDone() == cells.size();
	}

	/** Finished rows, columns and diagonals. */
	int getLines()
	{
		int lines = 0;
		for (int i = 0; i < size; i++)
		{
			lines += line(i * size, 1) + line(i, size);
		}
		return lines + line(0, size + 1) + line(size - 1, size - 1);
	}

	private int line(int start, int step)
	{
		for (int i = 0; i < size; i++)
		{
			if (!cells.get(start + i * step).isComplete())
			{
				return 0;
			}
		}
		return 1;
	}
}
