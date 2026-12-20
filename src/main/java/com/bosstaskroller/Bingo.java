package com.bosstaskroller;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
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
	/** Same for everyone in the group, null on an own card. */
	private String id;
	/** Code of the party the card belongs to. */
	private String party;
	/** Made up name of this player on a team card, null on other cards. */
	private String player;
	/** What everyone did for the team card, this player included. */
	private Map<String, Share> shares = new LinkedHashMap<>();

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

	@Nullable
	Share getOwnShare()
	{
		return player == null ? null : shares.get(player);
	}

	/** Writes down what this player did for the team. */
	void updateShare()
	{
		if (player == null)
		{
			return;
		}
		List<Share.Part> parts = new ArrayList<>();
		for (int i = 0; i < cells.size(); i++)
		{
			Task t = cells.get(i);
			if (t.getOwnKills() != 0 || t.getOwnValue() > 0 || t.getUnique() != null)
			{
				parts.add(new Share.Part(i, t.getOwnKills(), t.getOwnValue(), t.getUnique()));
			}
		}
		Share mine = shares.computeIfAbsent(player, p -> new Share());
		if (mine.getVersion() == 0 || !parts.equals(mine.getParts()))
		{
			mine.setVersion(mine.getVersion() + 1);
			mine.setParts(parts);
		}
	}

	/** Counts what the others did on the squares. */
	void addOthers()
	{
		for (Task t : cells)
		{
			t.setOtherKills(0);
			t.setOtherValue(0);
			t.setOtherUnique(null);
		}
		shares.forEach((p, share) ->
		{
			if (p.equals(player))
			{
				return;
			}
			for (Share.Part part : share.getParts())
			{
				Task t = cells.get(part.getSquare());
				t.setOtherKills(t.getOtherKills() + part.getKills());
				t.setOtherValue(t.getOtherValue() + part.getValue());
				if (part.getUnique() != null)
				{
					t.setOtherUnique(part.getUnique());
				}
			}
		});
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
