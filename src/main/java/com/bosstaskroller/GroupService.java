package com.bosstaskroller;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
import lombok.Getter;
import lombok.Value;

/**
 * Keeps one task in step with the RuneLite party. Everyone counts their own kills.
 * Use it on the Swing thread only. Messages come from other players, so they are checked before use.
 */
class GroupService
{
	private static final int MAX_AMOUNT = 2_000_000_000;

	private final TaskService service;
	@Getter
	private final PartyLink party;
	private final Map<Long, BossTaskRollerProgress> members = new LinkedHashMap<>();
	/** A task someone else rolled, waiting for a yes or no. */
	@Getter
	@Nullable
	private Offer offer;
	private String declined;

	@Value
	static class Offer
	{
		String id;
		Task task;
		String from;
	}

	GroupService(TaskService service, PartyLink party)
	{
		this.service = service;
		this.party = party;
	}

	/** Rolls a task for everyone in the party. */
	boolean roll()
	{
		Task t = party.isInParty() ? service.createTask(service.getGroup()) : null;
		if (t == null)
		{
			return false;
		}
		start(UUID.randomUUID().toString(), t);
		sendTask();
		return true;
	}

	void accept()
	{
		if (offer != null)
		{
			start(offer.getId(), offer.getTask());
		}
	}

	private void start(String id, Task t)
	{
		offer = null;
		t.setGroup(true);
		t.setRolledAt(System.currentTimeMillis());
		service.setGroup(id, t);
		sendProgress();
	}

	void decline()
	{
		if (offer != null)
		{
			declined = offer.getId();
			offer = null;
		}
	}

	/** Progress of the other members on the current group task. */
	Map<String, BossTaskRollerProgress> getMembers()
	{
		return members.entrySet().stream()
			.filter(e -> e.getValue().getId().equals(service.getGroupId()))
			.collect(Collectors.toMap(e -> party.getName(e.getKey()), Map.Entry::getValue, (a, b) -> a, LinkedHashMap::new));
	}

	private void sendTask()
	{
		Task t = service.getGroup();
		if (t != null && party.isInParty())
		{
			party.send(new BossTaskRollerTask(service.getGroupId(), t.getBossId(), t.getGoal(), t.getAmount()));
		}
	}

	void sendProgress()
	{
		Task t = service.getGroup();
		if (t != null && party.isInParty())
		{
			party.send(new BossTaskRollerProgress(service.getGroupId(), t.getKills(), t.getTotalValue(), t.getElapsed(), t.isComplete()));
		}
	}

	/** Someone, maybe this player, just joined and needs to hear what the group is doing. */
	void onJoin()
	{
		sendTask();
		sendProgress();
	}

	void onLeave(long memberId)
	{
		members.remove(memberId);
	}

	void onPartyChanged()
	{
		members.clear();
		offer = null;
	}

	void onTask(BossTaskRollerTask m)
	{
		if (party.isMe(m.getMemberId()) || !isValid(m) || m.getId().equals(declined))
		{
			return;
		}
		if (m.getId().equals(service.getGroupId()))
		{
			sendProgress();
			return;
		}
		Task t = new Task();
		t.setBossId(m.getBoss());
		t.setGoal(m.getGoal());
		t.setAmount(m.getAmount());
		offer = new Offer(m.getId(), t, party.getName(m.getMemberId()));
	}

	private boolean isValid(BossTaskRollerTask m)
	{
		Boss b = m.getBoss() == null ? null : service.findBoss(m.getBoss());
		return isValidId(m.getId()) && b != null && m.getGoal() != null && b.supports(m.getGoal())
			&& m.getAmount() > 0 && m.getAmount() <= MAX_AMOUNT;
	}

	private static boolean isValidId(String id)
	{
		return id != null && id.length() == 36;
	}

	void onProgress(BossTaskRollerProgress m)
	{
		if (!party.isMe(m.getMemberId()) && isValidId(m.getId()))
		{
			members.put(m.getMemberId(), m);
		}
	}

	/** How far a member is, in this player's own words. */
	String describe(BossTaskRollerProgress m)
	{
		Task t = new Task();
		Task mine = service.getGroup();
		t.setGoal(mine.getGoal());
		t.setAmount(mine.getAmount());
		t.setManual(Math.max(0, Math.min(99_999, m.getKills())));
		t.setElapsed(Math.max(0, m.getElapsed()));
		t.getDrops().add(new Drop(0, "", 1, Math.max(0, m.getValue())));
		if (t.getGoal() == GoalType.UNIQUE && m.isComplete())
		{
			return "Got one! " + Task.kills(t.getKills());
		}
		return t.status();
	}
}
