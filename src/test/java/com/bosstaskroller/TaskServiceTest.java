package com.bosstaskroller;

import com.google.gson.Gson;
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
				assertBetween(b.getId(), b.getMin(), b.getMax(), service.rollAmount(b));
				store.setSize(TaskSize.NORMAL);
				assertBetween(b.getId(), b.getMin(), b.getMax(), service.rollAmount(b));
				store.setSize(TaskSize.GRIND);
				assertBetween(b.getId(), b.getMax(), 2 * b.getMax(), service.rollAmount(b));
				store.setSize(TaskSize.CUSTOM);
				assertBetween(b.getId(), 5, 50, service.rollAmount(b));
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
		service.adjust(-1);
		assertEquals(0, t.getDone());
		service.adjust(1);
		service.onLoot("Vorkath", 732, 1, List.of());
		assertEquals(2, t.getDone());
		service.adjust(-1);
		assertEquals(1, t.getDone());
		for (int i = 0; i < 200; i++)
		{
			service.onLoot("Vorkath", 732, 1, List.of());
		}
		assertTrue(t.isComplete());
		service.adjust(-1);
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
}
