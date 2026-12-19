package com.bosstaskroller;

import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import net.runelite.client.party.messages.PartyMemberMessage;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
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
	private String code = "code";
	private Player ann;
	private Player bob;

	private class Player implements PartyLink
	{
		private final long id;
		private final TaskService service;
		private final GroupService group;
		private final FakeStore store = new FakeStore();
		private final List<String> news = new ArrayList<>();

		Player(long id) throws Exception
		{
			this.id = id;
			service = new TaskService(BossTaskRollerPlugin.loadBosses(gson), gson, store, new Random(id));
			group = new GroupService(service, this);
			group.setOnNews(news::add);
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
					else if (copy instanceof BossTaskRollerBingo)
					{
						p.group.onRace((BossTaskRollerBingo) copy);
					}
					else if (copy instanceof BossTaskRollerBingoProgress)
					{
						p.group.onRaceProgress((BossTaskRollerBingoProgress) copy);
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
			return isInParty() ? code : null;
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

	/** Everyone moves to a party with another code. */
	private void otherParty()
	{
		List<Player> all = new ArrayList<>(party);
		party.clear();
		code = "other";
		all.forEach(p -> p.group.onPartyChanged());
	}

	private void finish(Player p, int... squares)
	{
		for (int i : squares)
		{
			Task t = p.service.getRace().getCells().get(i);
			p.service.adjust(t, t.getAmount());
		}
		p.group.sendRaceProgress();
		deliver();
	}

	@Test
	public void everyoneGetsTheTaskAndCompletesTheirOwn() throws Exception
	{
		assertTrue(ann.group.roll());
		deliver();
		Task a = ann.service.getGroup();
		Task b = bob.service.getGroup();
		assertEquals(ann.service.describe(a), bob.service.describe(b));
		assertEquals(ann.service.getGroupId(), bob.service.getGroupId());
		assertTrue(bob.group.isNewTask());
		assertFalse(ann.group.isNewTask());
		assertEquals(List.of("New group task: " + ann.service.describe(a)), bob.news);

		bob.service.adjust(b, b.getAmount());
		bob.group.sendProgress();
		deliver();
		assertTrue(b.isComplete());
		assertFalse(a.isComplete());
		assertTrue(ann.group.getMembers().get("P2").isComplete());
		assertFalse(bob.group.getMembers().get("P1").isComplete());
		assertFalse(ann.group.getMembers().containsKey("P1"));
		assertEquals(List.of("P2 finished the group task."), ann.news);
		assertTrue("Ann is not done", bob.group.isTaskOpen());

		// Someone who joins later gets it too and sees how far the others are
		Player cas = new Player(3);
		cas.joinParty();
		assertEquals(ann.service.getGroupId(), cas.service.getGroupId());
		assertEquals(0, cas.service.getGroup().getKills());
		assertEquals(2, cas.group.getMembers().size());
		assertTrue(cas.group.getMembers().get("P2").isComplete());
		assertEquals("no second message", 1, ann.news.size());

		bob.group.onLeave(1);
		assertFalse(bob.group.getMembers().containsKey("P1"));
	}

	@Test
	public void aNewRollKeepsTheOldTaskInTheLog()
	{
		ann.group.roll();
		deliver();
		Task old = bob.service.getGroup();
		bob.service.adjust(old, 1);
		// Bob's clock is behind: the roll still has to win
		ann.service.setGroup(ann.service.getGroupId(), ann.service.getGroupAt() + 5000, code, ann.service.getGroup());
		ann.group.onJoin();
		ann.group.roll();
		deliver();
		assertEquals(ann.service.getGroupId(), bob.service.getGroupId());
		assertEquals(List.of(old), bob.service.getFinished());
		assertTrue("nothing done, nothing to keep", ann.service.getFinished().isEmpty());
	}

	@Test
	public void rollingAtTheSameTimeEndsInOneTask()
	{
		ann.group.roll();
		bob.group.roll();
		ann.group.rollRace(3);
		bob.group.rollRace(3);
		deliver();
		assertEquals(ann.service.getGroupId(), bob.service.getGroupId());
		assertEquals(ann.service.describe(ann.service.getGroup()), bob.service.describe(bob.service.getGroup()));
		assertEquals(ann.service.getRace().getId(), bob.service.getRace().getId());
	}

	@Test
	public void partiesDontMix() throws Exception
	{
		Player cas = new Player(3);
		ann.group.roll();
		deliver();
		String id = ann.service.getGroupId();
		otherParty();
		cas.joinParty();
		cas.group.roll();
		deliver();
		// Ann's task is newer, but this party is doing Cas's
		cas.service.setGroup(cas.service.getGroupId(), 5, code, cas.service.getGroup());
		ann.joinParty();
		assertEquals(cas.service.getGroupId(), ann.service.getGroupId());
		assertNotEquals(id, cas.service.getGroupId());
	}

	@Test
	public void finishedTasksAreNotHandedOutAgain()
	{
		ann.group.roll();
		deliver();
		party.remove(bob);
		bob.service.finishGroup();
		bob.service.reload();
		bob.joinParty();
		assertNull(bob.service.getGroup());
	}

	@Test
	public void waitsForTheAccount()
	{
		bob.store.setReady(false);
		ann.group.roll();
		ann.group.rollRace(3);
		deliver();
		assertNull(bob.service.getGroup());
		assertNull(bob.service.getRace());
		bob.store.setReady(true);
		bob.service.reload();
		bob.group.onAccount();
		deliver();
		assertEquals(ann.service.getGroupId(), bob.service.getGroupId());
		assertEquals(ann.service.getRace().getId(), bob.service.getRace().getId());
		assertEquals(1, ann.group.getMembers().size());
	}

	@Test
	public void race() throws Exception
	{
		assertTrue(ann.group.rollRace(3));
		deliver();
		Bingo a = ann.service.getRace();
		Bingo b = bob.service.getRace();
		assertTrue(bob.group.isNewRace());
		for (int i = 0; i < 9; i++)
		{
			assertEquals(ann.service.describe(a.getCells().get(i)), bob.service.describe(b.getCells().get(i)));
		}
		assertFalse(ann.group.isRaceOpen());
		assertNull(ann.service.getBingo());

		finish(bob, 0, 1);
		assertEquals(0, a.getDone());
		assertTrue(ann.group.isRaceOpen());
		assertEquals("P2", ann.group.getStandings().get(0).getName());
		assertNull(GroupService.firstLine(ann.group.getStandings()));
		finish(bob, 2);
		assertEquals(List.of("P2 has a bingo line in the group race!"), ann.news);
		Thread.sleep(5);
		finish(ann, 0, 3, 6, 4);
		// Ann has more squares, but Bob had a line first
		assertTrue(ann.group.getStandings().get(0).isMe());
		assertEquals("P2", GroupService.firstLine(ann.group.getStandings()).getName());
		assertTrue(GroupService.firstLine(bob.group.getStandings()).isMe());

		finish(bob, 3, 4, 5, 6, 7, 8);
		Thread.sleep(5);
		finish(ann, 1, 2, 5, 7, 8);
		for (Player p : List.of(ann, bob))
		{
			List<GroupService.Standing> s = p.group.getStandings();
			assertEquals(p == bob, s.get(0).isMe());
			assertEquals(9, s.get(1).getDone());
			assertFalse(p.group.isRaceOpen());
		}
		// Taking a kill back takes the line back as well
		bob.service.adjust(b.getCells().get(4), -1);
		assertEquals(0, b.getCardAt());
		assertTrue(b.getLineAt() > 0);

		// Kept after a restart, and own cards stay separate
		ann.service.rollBingo(5);
		ann.service.reload();
		assertEquals(a, ann.service.getRace());
		assertEquals(25, ann.service.getBingo().getCells().size());
	}

	@Test
	public void killsCountForTheRace()
	{
		ann.group.rollRace(3);
		deliver();
		List<String> told = new ArrayList<>();
		ann.service.setOnReached(told::add);
		Task t = ann.service.getRace().getCells().get(0);
		t.setBossId("vorkath");
		t.setAmount(1);
		ann.service.getRace().getCells().subList(1, 9).forEach(o -> o.setBossId("zulrah"));
		assertTrue(ann.service.onLoot("Vorkath", 732, 1, List.of()));
		assertEquals(List.of("Race square done: Kill 1 Vorkath"), told);
		assertEquals(1, ann.service.getRace().getSquares());
	}

	@Test
	public void badMessagesAreIgnored()
	{
		String id = "00000000-0000-0000-0000-000000000000";
		for (BossTaskRollerTask m : List.of(
			new BossTaskRollerTask(null, "vorkath", GoalType.KILLS, 5, 1),
			new BossTaskRollerTask("x", "vorkath", GoalType.KILLS, 5, 1),
			new BossTaskRollerTask(id, "<html>", GoalType.KILLS, 5, 1),
			new BossTaskRollerTask(id, null, GoalType.KILLS, 5, 1),
			new BossTaskRollerTask(id, "vorkath", null, 5, 1),
			new BossTaskRollerTask(id, "jad", GoalType.GP, 5, 1),
			new BossTaskRollerTask(id, "vorkath", GoalType.KILLS, -1, 1),
			new BossTaskRollerTask(id, "vorkath", GoalType.KILLS, 5, -1),
			new BossTaskRollerTask(id, "vorkath", GoalType.KILLS, 5, Long.MAX_VALUE)))
		{
			m.setMemberId(2);
			ann.group.onTask(m);
			assertNull(ann.service.getGroup());
		}
		BossTaskRollerBingo.Square ok = new BossTaskRollerBingo.Square("vorkath", GoalType.KILLS, 5);
		BossTaskRollerBingo.Square bad = new BossTaskRollerBingo.Square("vorkath", GoalType.TIME, 5);
		for (BossTaskRollerBingo m : List.of(
			new BossTaskRollerBingo(id, 1, 3, null),
			new BossTaskRollerBingo(id, 1, 3, Collections.nCopies(8, ok)),
			new BossTaskRollerBingo(id, 1, 3, Collections.nCopies(9, bad)),
			new BossTaskRollerBingo(id, 1, 3, Collections.nCopies(9, null)),
			new BossTaskRollerBingo(id, 1, 100, Collections.nCopies(10000, ok)),
			new BossTaskRollerBingo("x", 1, 3, Collections.nCopies(9, ok))))
		{
			m.setMemberId(2);
			ann.group.onRace(m);
			assertNull(ann.service.getRace());
		}
		ann.group.onProgress(new BossTaskRollerProgress(null, 1, 1, 1, false));
		ann.group.roll();
		BossTaskRollerProgress odd = new BossTaskRollerProgress(ann.service.getGroupId(), -5, -5, Long.MIN_VALUE, false);
		odd.setMemberId(2);
		ann.group.onProgress(odd);
		assertEquals("0 / " + ann.service.getGroup().getAmount(), ann.group.describe(ann.group.getMembers().get("P2")));

		// A win without the squares for it is no win
		ann.group.rollRace(5);
		BossTaskRollerBingoProgress fake = new BossTaskRollerBingoProgress(ann.service.getRace().getId(), 1 << 30 | 3, 1, 1);
		fake.setMemberId(2);
		ann.group.onRaceProgress(fake);
		GroupService.Standing s = ann.group.getStandings().get(0);
		assertEquals(2, s.getDone());
		assertEquals(0, s.getLineAt() + s.getCardAt());
	}
}
