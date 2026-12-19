package com.bosstaskroller;

import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Before;
import org.junit.Test;

public class TaskServiceTest
{
	private final Gson gson = new Gson();
	private final FakeStore store = new FakeStore();
	private List<Boss> bosses;
	private TaskService service;

	@Before
	public void setUp() throws Exception
	{
		bosses = BossTaskRollerPlugin.loadBosses(gson);
		service = new TaskService(bosses, gson, store, new Random(1));
	}

	private Task rollOnly(String id)
	{
		service.setIncluded(bosses, false);
		service.setIncluded(bosses.stream().filter(b -> b.getId().equals(id)).collect(Collectors.toList()), true);
		Task t = service.roll();
		assertEquals(id, t.getBossId());
		return t;
	}

	private static KillCountMessage kc(String message)
	{
		KillCountMessage m = KillCountMessage.parse(message);
		assertNotNull(message, m);
		return m;
	}

	private static Drop drop(int id, long qty, long value)
	{
		return new Drop(id, "Item " + id, qty, value);
	}

	private void assertBetween(String id, int lo, int hi, int value)
	{
		assertTrue(id + " " + value, value >= lo && value <= hi);
	}

	@Test
	public void everyBossHasDataAndAPicture()
	{
		assertEquals(104, bosses.size());
		for (Boss b : bosses)
		{
			assertNotNull(b.getId(), b.getGroup());
			assertTrue(b.getId(), b.getMin() > 0 && b.getMax() >= b.getMin() && b.getStep() > 0);
			assertNotNull(b.getId(), getClass().getResource("bosses/" + b.getId() + ".png"));
		}
		assertEquals(79, service.getPool().size());
	}

	@Test
	public void amountsStayInRange()
	{
		for (Boss b : bosses)
		{
			for (int i = 0; i < 100; i++)
			{
				store.setSize(TaskSize.QUICK);
				assertBetween(b.getId(), b.getMin(), b.getMax(), service.rollAmount(b, GoalType.KILLS));
				store.setSize(TaskSize.NORMAL);
				assertBetween(b.getId(), b.getMin(), b.getMax(), service.rollAmount(b, GoalType.KILLS));
				store.setSize(TaskSize.GRIND);
				assertBetween(b.getId(), b.getMax(), 2 * b.getMax(), service.rollAmount(b, GoalType.KILLS));
				store.setSize(TaskSize.CUSTOM);
				assertBetween(b.getId(), 5, 50, service.rollAmount(b, GoalType.KILLS));
			}
		}
	}

	@Test
	public void killCountMessages()
	{
		assertEquals(new KillCountMessage("duke sucellus", 75), kc("Your Duke Sucellus kill count is: <col=ff0000>75</col>."));
		assertEquals(new KillCountMessage("wintertodt", 1597), kc("Your subdued Wintertodt count is: <col=ff0000>1,597</col>."));
		assertEquals("chambers of xeric challenge mode", kc("Your completed Chambers of Xeric Challenge Mode count is: <col=ff0000>3</col>.").getBoss());
		assertEquals("theatre of blood hard mode", kc("Your completed Theatre of Blood: Hard Mode count is: <col=ff0000>3</col>.").getBoss());
		assertEquals("corrupted gauntlet", kc("Your Corrupted Gauntlet completion count is: <col=ff0000>5</col>.").getBoss());
		assertEquals("barrows chest", kc("Your Barrows chest count is: <col=ff0000>85</col>.").getBoss());
		assertEquals("lunar chest", kc("Your Lunar Chest count is: <col=ff0000>14</col>.").getBoss());
		assertNull(KillCountMessage.parse("Your reward is: 500 coins"));
		assertNull(KillCountMessage.parse("Your Prayer level is: 70"));
	}

	@Test
	public void lootAndKillCountAreOneKill()
	{
		Task t = rollOnly("duke-sucellus");
		assertTrue(service.onLoot("Duke Sucellus", 758, 1, List.of(drop(1, 10, 100), drop(2, 1, 5))));
		assertTrue(service.onKillCount(kc("Your Duke Sucellus kill count is: <col=ff0000>76</col>.")));
		assertEquals(1, t.getDone());
		// The same count shown again is not another kill
		assertFalse(service.onKillCount(kc("Your Duke Sucellus kill count is: <col=ff0000>76</col>.")));
		// A kill without loot, such as someone else's drop in a team
		service.onKillCount(kc("Your Duke Sucellus kill count is: <col=ff0000>77</col>."));
		assertEquals(2, t.getDone());
		assertEquals(2, t.getDrops().size());
		service.onLoot("Duke Sucellus", 758, 1, List.of(drop(1, 5, 50)));
		assertEquals(15, t.getDrops().get(0).getQuantity());
		assertEquals(155, t.getTotalValue());
	}

	@Test
	public void otherBossesAndVariantsAreIgnored()
	{
		Task t = rollOnly("duke-sucellus");
		assertFalse(service.onLoot("Vardorvis", 784, 1, List.of()));
		assertFalse(service.onLoot("Duke Sucellus", 1099, 1, List.of()));
		assertFalse(service.onKillCount(kc("Your Vardorvis kill count is: <col=ff0000>3</col>.")));
		assertEquals(0, t.getDone());
		t = rollOnly("awakened-duke");
		assertFalse(service.onLoot("Duke Sucellus", 758, 1, List.of()));
		assertTrue(service.onLoot("Duke Sucellus", 1099, 1, List.of()));
		assertEquals(1, t.getDone());
	}

	@Test
	public void rewardsThatAreNotKillsOnlyAddDrops()
	{
		Task t = rollOnly("wintertodt");
		assertTrue(service.onLoot("event/Reward cart (Wintertodt)", -1, 1, List.of(drop(1, 1, 1))));
		assertEquals(0, t.getDone());
		service.onKillCount(kc("Your subdued Wintertodt count is: <col=ff0000>598</col>."));
		assertEquals(1, t.getDone());
		t = rollOnly("barrows");
		service.onLoot("event/Barrows", -1, 1, List.of());
		service.onKillCount(kc("Your Barrows chest count is: <col=ff0000>86</col>."));
		assertEquals(1, t.getDone());
	}

	@Test
	public void manualCorrectionsStack()
	{
		Task t = rollOnly("vorkath");
		service.adjust(t, -1);
		assertEquals(0, t.getDone());
		service.adjust(t, 1);
		service.onLoot("Vorkath", 732, 1, List.of());
		assertEquals(2, t.getDone());
		service.adjust(t, -1);
		assertEquals(1, t.getDone());
		for (int i = 0; i < 200; i++)
		{
			service.onLoot("Vorkath", 732, 1, List.of());
		}
		assertTrue(t.isComplete());
		service.adjust(t, -1);
		assertEquals(t.getAmount() - 1, t.getDone());
	}

	@Test
	public void savesPerAccount()
	{
		Task t = rollOnly("vorkath");
		service.onLoot("Vorkath", 732, 1, List.of(drop(1, 2, 3)));
		service.reload();
		assertEquals(t, service.getCurrent());
		service.finish();
		assertNull(service.getCurrent());
		service.undoFinish();
		assertEquals(1, service.getCurrent().getDone());
		service.finish();

		String first = store.getState();
		store.setState(null);
		service.reload();
		assertTrue(service.getFinished().isEmpty());
		store.setState(first);
		service.reload();
		assertEquals(1, service.getFinished().size());
		store.setState("{broken");
		service.reload();
		assertNull(service.getCurrent());
		store.setReady(false);
		assertNull(service.roll());
	}

	private Task goal(String id, GoalType g)
	{
		store.setGoals(EnumSet.of(g));
		Task t = rollOnly(id);
		assertEquals(g, t.getGoal());
		return t;
	}

	@Test
	public void goalsFitTheirBosses()
	{
		store.setGoals(EnumSet.allOf(GoalType.class));
		service.setIncluded(bosses, true);
		for (int i = 0; i < 3000; i++)
		{
			Task t = service.roll();
			Boss b = service.boss(t);
			assertTrue(b.getId() + t.getGoal(), b.supports(t.getGoal()));
			assertTrue(t.getAmount() > 0);
			if (t.getGoal() == GoalType.GP)
			{
				assertTrue(t.getAmount() >= 100_000 && t.getAmount() <= 30_000_000);
			}
			assertFalse(service.describe(t).isEmpty() || t.status().isEmpty());
		}
		store.setGoals(EnumSet.noneOf(GoalType.class));
		assertNull(service.roll());
	}

	@Test
	public void uniqueGoal()
	{
		Task t = goal("zulrah", GoalType.UNIQUE);
		List<String> told = new ArrayList<>();
		service.setOnReached(told::add);
		service.onLoot("Zulrah", 725, 1, List.of(new Drop(1, "Zulrah's scales", 100, 5000)));
		assertFalse(t.isComplete());
		assertEquals("1 kill", t.status());
		service.onLoot("Zulrah", 725, 1, List.of(new Drop(2, "Tanzanite fang", 1, 5000)));
		assertTrue(t.isComplete());
		assertEquals("Tanzanite fang", t.status());
		assertEquals(List.of("Boss task done: Get a unique from Zulrah"), told);
		assertTrue(service.findBoss("hueycoatl").isUnique("Tome of earth (empty)"));
		assertTrue(service.findBoss("zulrah").isUnique("Zul-andra teleport"));
		assertTrue(service.findBoss("mad-angel").isUnique("Ardeaglais teleport"));
	}

	@Test
	public void gpGoal()
	{
		Task t = goal("vorkath", GoalType.GP);
		t.setAmount(1_300_000);
		assertEquals("Make 1.3M gp from Vorkath", service.describe(t));
		service.onLoot("Vorkath", 732, 1, List.of(drop(1, 2, 900_000)));
		assertEquals("900K / 1.3M", t.status());
		service.onLoot("Vorkath", 732, 1, List.of(drop(1, 2, 900_000)));
		assertTrue(t.isComplete());
	}

	@Test
	public void timeGoal()
	{
		Task t = goal("vorkath", GoalType.TIME);
		t.setAmount(30);
		assertFalse(service.onLoot("Vorkath", 732, 1, List.of()));
		assertFalse(service.onTime(600));
		service.setRunning(t, true);
		assertTrue(service.onTime(60_000));
		service.onLoot("Vorkath", 732, 1, List.of());
		assertEquals("29:00 left, 1 kill", t.status());
		// The clock is paused after a restart, but the time is kept
		service.reload();
		t = service.getCurrent();
		assertFalse(t.isRunning());
		assertEquals(60_000, t.getElapsed());
		service.setRunning(t, true);
		service.onTime(29 * Task.MINUTE);
		assertTrue(t.isComplete() && !t.isRunning());
		assertFalse(service.onLoot("Vorkath", 732, 1, List.of()));
		assertEquals("Time's up, 1 kill", t.status());
		service.finish();
		Task next = goal("vorkath", GoalType.TIME);
		next.setAmount(30);
		assertEquals(1, service.getBest(next));
	}

	@Test
	public void bingo()
	{
		store.setGoals(EnumSet.allOf(GoalType.class));
		assertTrue(service.rollBingo(5));
		Bingo b = service.getBingo();
		assertEquals(25, b.getCells().stream().map(Task::getBossId).distinct().count());
		assertTrue(b.getCells().stream().noneMatch(t -> t.getGoal() == GoalType.TIME));

		store.setGoals(EnumSet.of(GoalType.KILLS));
		service.rollBingo(3);
		Bingo card = service.getBingo();
		List<String> told = new ArrayList<>();
		service.setOnReached(told::add);
		for (int i : new int[]{0, 4, 8})
		{
			Boss boss = bosses.get(i);
			card.getCells().get(i).setBossId("vorkath");
			card.getCells().get(i).setAmount(2);
			assertNotNull(boss);
		}
		service.onLoot("Vorkath", 732, 1, List.of());
		assertEquals(0, card.getDone());
		service.onLoot("Vorkath", 732, 1, List.of(drop(1, 1, 1)));
		assertEquals(3, card.getDone());
		assertEquals(1, card.getLines());
		assertEquals(4, told.size());
		assertEquals("Bingo! You finished a line.", told.get(3));
		// Finished squares stop collecting
		assertFalse(service.onLoot("Vorkath", 732, 1, List.of(drop(1, 1, 1))));
		service.reload();
		assertEquals(card, service.getBingo());
		card = service.getBingo();
		card.getCells().forEach(t -> t.setManual(1000));
		assertEquals(8, card.getLines());
		assertTrue(card.isComplete());
	}

	@Test
	public void readsSavesFromTheFirstVersion()
	{
		store.setState("{\"current\":{\"bossId\":\"vorkath\",\"amount\":20,\"rolledAt\":1,\"finishedAt\":0,\"kcKills\":3,\"lastKc\":70,"
			+ "\"lootKills\":3,\"manual\":0,\"drops\":[]},\"finished\":[]}");
		service.reload();
		assertEquals(GoalType.KILLS, service.getCurrent().getGoal());
		assertEquals("3 / 20", service.getCurrent().status());
	}

	@Test
	public void harderRaidModesCountForTheNormalRaid()
	{
		String[][] raids = {
			{"toa", "toa-expert", "Tombs of Amascut", "Tombs of Amascut: Expert Mode", "Tombs of Amascut: Entry Mode"},
			{"tob", "tob-hm", "Theatre of Blood", "Theatre of Blood: Hard Mode", "Theatre of Blood: Entry Mode"},
			{"cox", "cox-cm", "Chambers of Xeric", "Chambers of Xeric Challenge Mode", "Chambers of Something"}};
		for (String[] r : raids)
		{
			Task t = rollOnly(r[0]);
			t.setAmount(10);
			assertTrue(service.onKillCount(raid(r[2])));
			// Both modes can happen to be at the same count
			assertTrue(service.onKillCount(raid(r[3])));
			assertFalse(service.onKillCount(raid(r[3])));
			assertFalse(service.onKillCount(raid(r[4])));
			assertEquals(2, t.getDone());

			t = rollOnly(r[1]);
			assertFalse(service.onKillCount(raid(r[2])));
			assertTrue(service.onKillCount(raid(r[3])));
			assertEquals(1, t.getDone());
		}
	}

	private static KillCountMessage raid(String name)
	{
		return kc("Your completed " + name + " count is: <col=ff0000>22</col>.");
	}
}
