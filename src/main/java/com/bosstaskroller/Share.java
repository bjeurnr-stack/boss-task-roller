package com.bosstaskroller;

import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.Value;

/** What one player did for a team card. */
@Data
@NoArgsConstructor
@AllArgsConstructor
class Share
{
	private String name;
	private long version;
	/** Only squares the player did something for. */
	private List<Part> parts = new ArrayList<>();

	@Value
	@NoArgsConstructor(force = true)
	@AllArgsConstructor
	static class Part
	{
		int square;
		/** Can be below 0 for the owner, who corrects the team's count. */
		int kills;
		long value;
		String unique;
	}

	int getKills()
	{
		return Math.max(0, parts.stream().mapToInt(Part::getKills).sum());
	}
}
