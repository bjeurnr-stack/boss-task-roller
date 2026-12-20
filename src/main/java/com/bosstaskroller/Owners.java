package com.bosstaskroller;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import com.google.gson.reflect.TypeToken;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Remembers who owns the parties this player was in, also after a restart. */
class Owners
{
	private static final int MAX = 20;

	private final Gson gson;
	private final TaskStore store;
	/** Newest first. */
	private final List<Owner> list = new ArrayList<>();

	@Data
	@NoArgsConstructor
	@AllArgsConstructor
	static class Owner
	{
		/** Party code. */
		private String party;
		private String id;
		private long since;
		private String name;
		private boolean me;
	}

	Owners(Gson gson, TaskStore store)
	{
		this.gson = gson;
		this.store = store;
		try
		{
			String json = store.loadOwners();
			List<Owner> saved = json == null ? null : gson.fromJson(json, new TypeToken<List<Owner>>()
			{
			}.getType());
			if (saved != null)
			{
				list.addAll(saved);
			}
			list.removeIf(o -> o == null || o.getParty() == null || o.getId() == null);
		}
		catch (JsonSyntaxException e)
		{
			// Start again: the party tells who its owner is
			list.clear();
		}
	}

	@Nullable
	Owner get(@Nullable String party)
	{
		return list.stream().filter(o -> o.getParty().equals(party)).findFirst().orElse(null);
	}

	void put(Owner owner)
	{
		if (owner.equals(get(owner.getParty())))
		{
			return;
		}
		list.removeIf(o -> o.getParty().equals(owner.getParty()));
		list.add(0, owner);
		while (list.size() > MAX)
		{
			list.remove(MAX);
		}
		store.saveOwners(gson.toJson(list));
	}
}
