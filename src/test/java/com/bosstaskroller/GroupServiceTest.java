package com.bosstaskroller;

import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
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

		private void receive(PartyMemberMessage m)
		{
			if (m instanceof BossTaskRollerTask)
			{
				group.onTask((BossTaskRollerTask) m);
			}
			else if (m instanceof BossTaskRollerBingo)
			{
				group.onCard((BossTaskRollerBingo) m);
			}
			else if (m instanceof BossTaskRollerBingoProgress)
			{
				group.onRaceProgress((BossTaskRollerBingoProgress) m);
			}
			else if (m instanceof BossTaskRollerShare)
			{
				group.onShare((BossTaskRollerShare) m);
			}
			else if (m instanceof BossTaskRollerOwner)
			{
				group.onOwner((BossTaskRollerOwner) m);
			}
			else if (m instanceof BossTaskRollerAdjust)
			{
				group.onAdjust((BossTaskRollerAdjust) m);
			}
			else
			{
				group.onProgress((BossTaskRollerProgress) m);
			}
		}

		/** Closes RuneLite. */
		void leaveParty()
		{
			party.remove(this);
			party.forEach(p -> p.group.onLeave(id));
		}

		BossTaskRollerProgress member(String name)
		{
			return group.getMembers().stream().filter(m -> m.getName().equals(name)).findFirst()
				.map(GroupService.Member::getProgress).orElse(null);
		}

		Task square(int i)
		{
			return service.getTeam().getCells().get(i);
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
					p.receive(copy);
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
			party.add(this);
			group.onPartyChanged();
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
		public String getMyName()
		{
			return "P" + id;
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
		ann.group.createParty();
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
		p.group.sendChanges();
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
		bob.group.sendChanges();
		deliver();
		assertTrue(b.isComplete());
		assertFalse(a.isComplete());
		assertTrue(ann.member("P2").isComplete());
		assertFalse(bob.member("P1").isComplete());
		assertNull(ann.member("P1"));
		assertEquals(List.of("P2 finished the group task."), ann.news);
		assertTrue("Ann is not done", bob.group.isTaskOpen());

		// Someone who joins later gets it too and sees how far the others are
		Player cas = new Player(3);
		cas.joinParty();
		assertEquals(ann.service.getGroupId(), cas.service.getGroupId());
		assertEquals(0, cas.service.getGroup().getKills());
		assertEquals(2, cas.group.getMembers().size());
		assertTrue(cas.member("P2").isComplete());
		assertEquals("no second message", 1, ann.news.size());

		bob.group.onLeave(1);
		assertNull(bob.member("P1"));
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
	public void theFirstOwnerKeepsTheParty()
	{
		assertTrue(ann.group.isOwner());
		assertFalse(bob.group.isOwner());
		assertEquals("You", ann.group.getOwnerName());
		assertEquals("P1", bob.group.getOwnerName());
		assertFalse("only the owner rolls", bob.group.roll());
		assertFalse(bob.group.rollCard(BingoKind.TEAM, 3));
		bob.group.becomeOwner();
		assertFalse(bob.group.isOwner());

		// Nobody can take over while the owner is away, not even in a new session
		ann.leaveParty();
		bob.group.onPartyChanged();
		bob.group.becomeOwner();
		assertFalse(bob.group.isOwner());
		assertEquals("P1", bob.group.getOwnerName());
		// The owner is still the owner after a restart
		ann.group.onPartyChanged();
		ann.joinParty();
		assertTrue(ann.group.isOwner());
	}

	@Test
	public void aPartyWithoutAnOwnerCanGetOne() throws Exception
	{
		otherParty();
		ann.joinParty();
		bob.joinParty();
		assertNull(ann.group.getOwnerName());
		assertFalse(ann.group.roll());
		// Both press the button before they hear from each other
		bob.group.becomeOwner();
		Thread.sleep(5);
		ann.group.becomeOwner();
		deliver();
		assertTrue(bob.group.isOwner());
		assertFalse(ann.group.isOwner());
		assertEquals("P2", ann.group.getOwnerName());
		// Someone new hears who the owner is while the owner is away
		bob.leaveParty();
		Player cas = new Player(3);
		cas.joinParty();
		assertEquals("P2", cas.group.getOwnerName());
	}

	@Test
	public void onlyTheOwnerCorrectsKills() throws Exception
	{
		ann.group.roll();
		ann.group.rollCard(BingoKind.RACE, 3);
		deliver();
		assertTrue(ann.group.canAdjust(ann.service.getGroupParty()));
		assertFalse(bob.group.canAdjust(bob.service.getGroupParty()));

		ann.group.adjust(2, null, -1, 1);
		ann.group.adjust(2, BingoKind.RACE, 4, 1);
		deliver();
		assertEquals(1, bob.service.getGroup().getKills());
		assertEquals(0, ann.service.getGroup().getKills());
		assertEquals(1, ann.member("P2").getKills());
		assertEquals(1, bob.service.getRace().getCells().get(4).getKills());
		GroupService.Standing s = ann.group.getStandings().stream().filter(p -> !p.isMe()).findFirst().get();
		assertEquals(1, s.getKills(4));
		ann.group.adjust(2, null, -1, -1);
		deliver();
		assertEquals(0, bob.service.getGroup().getKills());

		// Others can't, not through the plugin and not with a message of their own
		bob.group.adjust(1, null, -1, 1);
		deliver();
		String id = ann.service.getGroupId();
		bob.send(new BossTaskRollerAdjust(id, 1, -1, 1));
		Player cas = new Player(3);
		cas.joinParty();
		cas.send(new BossTaskRollerAdjust(id, 2, -1, 1));
		ann.send(new BossTaskRollerAdjust(id, 2, -1, 500));
		ann.send(new BossTaskRollerAdjust(id, 2, 99, 1));
		ann.send(new BossTaskRollerAdjust(ann.service.getRace().getId(), 2, 99, 1));
		ann.send(new BossTaskRollerAdjust(null, 2, -1, 1));
		deliver();
		assertEquals(0, ann.service.getGroup().getKills());
		assertEquals(0, bob.service.getGroup().getKills());
	}

	/** A team card with a kill, a drop and a gp square in front. */
	private void teamCard()
	{
		ann.store.setGoals(EnumSet.of(GoalType.KILLS));
		ann.group.rollCard(BingoKind.TEAM, 3);
		List<Task> cells = ann.service.getTeam().getCells();
		for (int i = 0; i < 9; i++)
		{
			cells.get(i).setBossId(i == 0 ? "vorkath" : i == 1 ? "zulrah" : i == 2 ? "cerberus" : "kraken");
			cells.get(i).setGoal(i == 1 ? GoalType.UNIQUE : i == 2 ? GoalType.GP : GoalType.KILLS);
			cells.get(i).setAmount(i == 0 ? 5 : i == 1 ? 1 : i == 2 ? 1_000_000 : 50);
		}
		// Bob has not heard of the card yet, so he gets this one
		queue.clear();
		ann.group.onJoin();
		deliver();
	}

	private void vorkath(Player p, int times)
	{
		for (int i = 0; i < times; i++)
		{
			p.service.onLoot("Vorkath", 732, 1, List.of(new Drop(5, "Coins", 1, 1000)));
			p.group.sendChanges();
		}
		deliver();
	}

	@Test
	public void theTeamFillsInOneCard()
	{
		teamCard();
		assertEquals(ann.service.getTeam().getId(), bob.service.getTeam().getId());
		assertNotEquals(ann.service.getTeam().getPlayer(), bob.service.getTeam().getPlayer());
		assertTrue(bob.group.isNewCard());
		bob.news.clear();

		vorkath(ann, 2);
		vorkath(bob, 2);
		for (Player p : List.of(ann, bob))
		{
			assertEquals("4 / 5", p.square(0).status());
			assertEquals(2, p.square(0).getOwnKills());
			assertEquals(0, p.service.getTeam().getDone());
		}
		vorkath(bob, 1);
		assertTrue(ann.square(0).isComplete() && bob.square(0).isComplete());
		assertEquals(List.of("P2 finished a team square: Kill 5 Vorkath"), ann.news);
		// A finished square stops counting for everyone
		assertFalse(ann.service.onLoot("Vorkath", 732, 1, List.of()));

		// Drops and gp add up as well
		bob.service.onLoot("Zulrah", 725, 1, List.of(new Drop(1, "Tanzanite fang", 1, 5000)));
		for (Player p : List.of(ann, bob))
		{
			p.service.onLoot("Cerberus", 318, 1, List.of(new Drop(2, "Primordial crystal", 1, 600_000)));
			p.group.sendChanges();
		}
		deliver();
		assertEquals("Tanzanite fang", ann.square(1).status());
		assertTrue(ann.square(1).getDrops().isEmpty());
		assertEquals("1.2M / 1M", ann.square(2).status());
		assertEquals(600_000, ann.square(2).getOwnValue());
		assertEquals(1, ann.service.getTeam().getLines());
		assertEquals(1, bob.service.getTeam().getLines());
		assertTrue(ann.news.toString(), ann.news.contains("P2 finished a bingo line for the team!"));
	}

	@Test
	public void theOwnerCorrectsTheTeamsCount()
	{
		teamCard();
		vorkath(bob, 3);
		// Ann has no kills herself, but can still take one of the team's away
		ann.service.adjust(ann.square(0), -1);
		ann.group.sendChanges();
		deliver();
		assertEquals(2, ann.square(0).getKills());
		assertEquals(2, bob.square(0).getKills());
		assertEquals(3, bob.square(0).getOwnKills());
		vorkath(bob, 3);
		assertTrue(ann.square(0).isComplete());
		// Open again after a correction
		ann.service.adjust(ann.square(0), -1);
		ann.group.sendChanges();
		deliver();
		assertFalse(bob.square(0).isComplete());
	}

	@Test
	public void theTeamKeepsWhatAbsentPlayersDid() throws Exception
	{
		teamCard();
		vorkath(bob, 2);
		bob.leaveParty();
		// Someone who never met Bob still gets his kills
		Player cas = new Player(3);
		cas.joinParty();
		assertEquals(2, cas.square(0).getKills());
		assertEquals(3, cas.service.getTeam().getShares().size());
		// Bob goes on alone, and Cas meanwhile
		vorkath(bob, 1);
		vorkath(cas, 1);
		assertEquals(3, ann.square(0).getKills());
		ann.service.reload();
		assertEquals(3, ann.square(0).getKills());
		bob.service.reload();
		bob.joinParty();
		for (Player p : List.of(ann, bob, cas))
		{
			assertEquals(4, p.square(0).getKills());
			assertEquals(3, p.service.getTeam().getShares().size());
		}
	}

	@Test
	public void anOldSaveCatchesUp()
	{
		teamCard();
		String old = bob.store.getState();
		vorkath(bob, 3);
		// Bob's game crashed before it saved
		bob.leaveParty();
		bob.store.setState(old);
		bob.service.reload();
		bob.group.onPartyChanged();
		bob.joinParty();
		assertEquals(bob.square(0).getKills(), ann.square(0).getKills());
		vorkath(bob, 1);
		assertEquals(1, bob.square(0).getKills());
		assertEquals(1, ann.square(0).getKills());
	}

	@Test
	public void theTeamCardWaitsForTheAccount()
	{
		bob.store.setReady(false);
		teamCard();
		vorkath(ann, 2);
		assertNull(bob.service.getTeam());
		bob.store.setReady(true);
		bob.service.reload();
		bob.group.onAccount();
		deliver();
		assertEquals(2, bob.square(0).getKills());
		assertEquals(2, ann.service.getTeam().getShares().size());
	}

	@Test
	public void badSharesAreIgnored()
	{
		teamCard();
		String card = ann.service.getTeam().getId();
		String who = "00000000-0000-0000-0000-000000000000";
		for (BossTaskRollerShare m : List.of(
			new BossTaskRollerShare(card, "x", "P2", 1, List.of(new Share.Part(0, 5, 0, null)), true),
			new BossTaskRollerShare(card, who, "P2", 1, null, true),
			new BossTaskRollerShare(card, who, "P2", 0, List.of(new Share.Part(0, 5, 0, null)), true),
			new BossTaskRollerShare(who, who, "P2", 1, List.of(new Share.Part(0, 5, 0, null)), true),
			new BossTaskRollerShare(null, null, null, 1, List.of(), true)))
		{
			m.setMemberId(2);
			ann.group.onShare(m);
			assertEquals(2, ann.service.getTeam().getShares().size());
		}
		BossTaskRollerShare odd = new BossTaskRollerShare(card, who, "<img src=x>someone@example.com", 3, Arrays.asList(null,
			new Share.Part(99, 1, 1, null), new Share.Part(-1, 1, 1, null), new Share.Part(1, 1, 1, "<b>Not a drop"),
			new Share.Part(2, Integer.MAX_VALUE, Long.MIN_VALUE, null)), true);
		odd.setMemberId(2);
		ann.group.onShare(odd);
		assertEquals("Friend", ann.service.getTeam().getShares().get(who).getName());
		assertFalse(ann.square(1).isComplete());
		assertFalse(ann.square(2).isComplete());
	}

	@Test
	public void partiesDontMix() throws Exception
	{
		Player cas = new Player(3);
		ann.group.roll();
		deliver();
		String id = ann.service.getGroupId();
		otherParty();
		cas.group.createParty();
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
		ann.group.rollCard(BingoKind.RACE, 3);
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
		assertTrue(ann.group.rollCard(BingoKind.RACE, 3));
		deliver();
		Bingo a = ann.service.getRace();
		Bingo b = bob.service.getRace();
		assertTrue(bob.group.isNewCard());
		for (int i = 0; i < 9; i++)
		{
			assertEquals(ann.service.describe(a.getCells().get(i)), bob.service.describe(b.getCells().get(i)));
		}
		assertFalse(ann.group.isCardOpen(BingoKind.RACE));
		assertNull(ann.service.getBingo());

		finish(bob, 0, 1);
		assertEquals(0, a.getDone());
		assertTrue(ann.group.isCardOpen(BingoKind.RACE));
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
			assertFalse(p.group.isCardOpen(BingoKind.RACE));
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
		ann.group.rollCard(BingoKind.RACE, 3);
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
			ann.group.onCard(m);
			assertNull(ann.service.getRace());
		}
		ann.group.onProgress(new BossTaskRollerProgress(null, 1, 1, 1, false));
		ann.group.roll();
		BossTaskRollerProgress odd = new BossTaskRollerProgress(ann.service.getGroupId(), -5, -5, Long.MIN_VALUE, false);
		odd.setMemberId(2);
		ann.group.onProgress(odd);
		assertEquals("0 / " + ann.service.getGroup().getAmount(), ann.group.describe(ann.member("P2")));

		// A win without the squares for it is no win
		ann.group.rollCard(BingoKind.RACE, 5);
		BossTaskRollerBingoProgress fake = new BossTaskRollerBingoProgress(ann.service.getRace().getId(), 1 << 30 | 3, 1, 1, null);
		fake.setMemberId(2);
		ann.group.onRaceProgress(fake);
		GroupService.Standing s = ann.group.getStandings().get(0);
		assertEquals(2, s.getDone());
		assertEquals(0, s.getLineAt() + s.getCardAt());
	}
}
