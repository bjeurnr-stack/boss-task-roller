package com.bosstaskroller;

import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.runelite.client.party.messages.PartyMemberMessage;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Before;
import org.junit.Test;

public class GroupServiceTest
{
	private final Gson gson = new Gson();
	/** Everyone in the party. */
	private final List<Player> party = new ArrayList<>();
	private final List<Runnable> queue = new ArrayList<>();
	private Player ann;
	private Player bob;

	private class Player implements PartyLink
	{
		private final long id;
		private final TaskService service;
		private final GroupService group;

		Player(long id) throws Exception
		{
			this.id = id;
			service = new TaskService(BossTaskRollerPlugin.loadBosses(gson), gson, new FakeStore(), new Random(id));
			group = new GroupService(service, this);
		}

		void joinParty()
		{
			party.add(this);
			party.forEach(p -> queue.add(p.group::onJoin));
			deliver();
		}

		@Override
		public void send(PartyMemberMessage m)
		{
			// Through JSON and back to everyone, including the sender, like the real thing
			String json = gson.toJson(m);
			for (Player p : party)
			{
				queue.add(() ->
				{
					PartyMemberMessage copy = gson.fromJson(json, m.getClass());
					copy.setMemberId(id);
					if (copy instanceof BossTaskRollerTask)
					{
						p.group.onTask((BossTaskRollerTask) copy);
					}
					else
					{
						p.group.onProgress((BossTaskRollerProgress) copy);
					}
				});
			}
		}

		@Override
		public boolean isInParty()
		{
			return party.contains(this);
		}

		@Override
		public String getCode()
		{
			return "code";
		}

		@Override
		public void create()
		{
		}

		@Override
		public void join(String code)
		{
		}

		@Override
		public void leave()
		{
		}

		@Override
		public boolean isMe(long memberId)
		{
			return memberId == id;
		}

		@Override
		public String getName(long memberId)
		{
			return "P" + memberId;
		}
	}

	private void deliver()
	{
		int sent = 0;
		while (!queue.isEmpty())
		{
			queue.remove(0).run();
			assertTrue("messages keep bouncing", ++sent < 200);
		}
	}

	@Before
	public void setUp() throws Exception
	{
		ann = new Player(1);
		bob = new Player(2);
		ann.joinParty();
		bob.joinParty();
	}


	@Test
	public void sharesATaskAndProgress() throws Exception
	{
		assertTrue(ann.group.roll());
		deliver();
		assertNull(ann.group.getOffer());
		assertEquals("P1", bob.group.getOffer().getFrom());
		assertNull(bob.service.getGroup());
		bob.group.accept();
		deliver();
		assertEquals(ann.service.describe(ann.service.getGroup()), bob.service.describe(bob.service.getGroup()));
		assertEquals(ann.service.getGroupId(), bob.service.getGroupId());

		bob.service.adjust(bob.service.getGroup(), 1);
		bob.group.sendProgress();
		deliver();
		assertEquals(1, ann.group.getMembers().get("P2").getKills());
		assertEquals("1 / " + ann.service.getGroup().getAmount(), ann.group.describe(ann.group.getMembers().get("P2")));
		assertFalse(ann.group.getMembers().containsKey("P1"));

		// Someone who joins later gets the offer and sees how far the others are
		Player cas = new Player(3);
		cas.joinParty();
		assertNotNull(cas.group.getOffer());
		cas.group.accept();
		deliver();
		assertEquals(1, cas.group.getMembers().get("P2").getKills());
		assertEquals(2, cas.group.getMembers().size());

		bob.group.onLeave(1);
		assertFalse(bob.group.getMembers().containsKey("P1"));
	}

	@Test
	public void declinedTasksStayAway()
	{
		ann.group.roll();
		deliver();
		bob.group.decline();
		ann.group.onJoin();
		deliver();
		assertNull(bob.group.getOffer());
		ann.group.roll();
		deliver();
		assertNotNull(bob.group.getOffer());
	}

	@Test
	public void badMessagesAreIgnored()
	{
		String id = "00000000-0000-0000-0000-000000000000";
		for (BossTaskRollerTask m : List.of(
			new BossTaskRollerTask(null, "vorkath", GoalType.KILLS, 5),
			new BossTaskRollerTask("x", "vorkath", GoalType.KILLS, 5),
			new BossTaskRollerTask(id, "<html>", GoalType.KILLS, 5),
			new BossTaskRollerTask(id, null, GoalType.KILLS, 5),
			new BossTaskRollerTask(id, "vorkath", null, 5),
			new BossTaskRollerTask(id, "jad", GoalType.GP, 5),
			new BossTaskRollerTask(id, "vorkath", GoalType.KILLS, -1)))
		{
			m.setMemberId(2);
			ann.group.onTask(m);
			assertNull(ann.group.getOffer());
		}
		ann.group.onProgress(new BossTaskRollerProgress(null, 1, 1, 1, false));
		ann.group.roll();
		BossTaskRollerProgress odd = new BossTaskRollerProgress(ann.service.getGroupId(), -5, -5, Long.MIN_VALUE, false);
		odd.setMemberId(2);
		ann.group.onProgress(odd);
		assertEquals("0 / " + ann.service.getGroup().getAmount(), ann.group.describe(ann.group.getMembers().get("P2")));
	}
}
