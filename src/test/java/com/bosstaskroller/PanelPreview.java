package com.bosstaskroller;

import com.google.gson.Gson;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;
import javax.imageio.ImageIO;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import net.runelite.client.party.messages.PartyMemberMessage;
import net.runelite.client.ui.laf.RuneLiteLAF;

/** Draws the side panel to pictures, without the game: gradlew preview */
public class PanelPreview
{
	private static final FakeStore STORE = new FakeStore();
	private static boolean inParty;
	private static File out;
	private static BossTaskPanel panel;
	private static TaskService service;
	private static GroupService group;

	private static final PartyLink PARTY = new PartyLink()
	{
		@Override
		public boolean isInParty()
		{
			return inParty;
		}

		@Override
		public String getCode()
		{
			return "dragon-mystic-rune-cape";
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
		public void send(PartyMemberMessage message)
		{
		}

		@Override
		public boolean isMe(long memberId)
		{
			return false;
		}

		@Override
		public String getMyName()
		{
			return "Me";
		}

		@Override
		public String getName(long memberId)
		{
			return memberId == 1 ? "Friend One" : "<b>Friend Two";
		}
	};

	public static void main(String[] args) throws Exception
	{
		out = new File(args[0]);
		SwingUtilities.invokeAndWait(() ->
		{
			RuneLiteLAF.setup();
			try
			{
				Gson gson = new Gson();
				service = new TaskService(BossTaskRollerPlugin.loadBosses(gson), gson, STORE, new Random(3));
			}
			catch (Exception e)
			{
				throw new IllegalStateException(e);
			}
			group = new GroupService(service, PARTY);
			panel = new BossTaskPanel(service, group, (label, d) -> label.setText("" + d.getQuantity()), () -> { });
		});
		Thread.sleep(1500);
		SwingUtilities.invokeAndWait(PanelPreview::draw);
		System.exit(0);
	}

	private static void roll(String id, GoalType goal)
	{
		STORE.setGoals(EnumSet.of(goal));
		STORE.setExcluded(service.getBosses().stream().map(Boss::getId).filter(i -> !i.equals(id)).collect(Collectors.toSet()));
		service.reload();
		service.roll();
	}

	private static void draw()
	{
		shot("1", 0);
		roll("zulrah", GoalType.UNIQUE);
		service.onLoot("Zulrah", 725, 1, List.of(new Drop(1, "Zulrah's scales", 211, 21000), new Drop(2, "Magic fang", 1, 1200000)));
		shot("2", 0);
		service.finish();
		roll("vorkath", GoalType.GP);
		service.onLoot("Vorkath", 732, 1, List.of(new Drop(3, "Superior dragon bones", 14, 420000)));
		shot("3", 0);
		roll("duke-sucellus", GoalType.TIME);
		service.setRunning(service.getCurrent(), true);
		service.onTime(754_000);
		service.onLoot("Duke Sucellus", 758, 1, List.of());
		shot("4", 0);

		STORE.setGoals(EnumSet.allOf(GoalType.class));
		STORE.setExcluded(null);
		STORE.setState(null);
		service.reload();
		service.rollBingo(3);
		List<Task> cells = service.getBingo().getCells();
		for (int i : new int[]{0, 1, 2, 5})
		{
			cells.get(i).setManual(500);
			cells.get(i).setUnique("x");
			cells.get(i).addDrop(new Drop(1, "Coins", 1, 99_000_000));
		}
		cells.get(4).setManual(3);
		shot("5", 1);
		service.rollBingo(5);
		shot("6", 1);

		shot("7", 2);
		inParty = true;
		shot("14", 2);
		group.becomeOwner();
		shot("8", 2);
		BossTaskRollerTask m = new BossTaskRollerTask("00000000-0000-0000-0000-000000000001", "cerberus", GoalType.KILLS, 40, 1);
		m.setMemberId(1);
		group.onTask(m);
		service.adjust(service.getGroup(), 12);
		for (int i = 1; i < 3; i++)
		{
			BossTaskRollerProgress p = new BossTaskRollerProgress(m.getId(), i * 20, 0, 0, i == 2);
			p.setMemberId(i);
			group.onProgress(p);
		}
		shot("9", 2);
		shot("12", 1);
		group.rollCard(BingoKind.RACE, 3);
		for (int i : new int[]{0, 1, 4})
		{
			service.getRace().getCells().get(i).setManual(500);
			service.getRace().getCells().get(i).setUnique("x");
			service.getRace().getCells().get(i).addDrop(new Drop(1, "Coins", 1, 99_000_000));
		}
		for (int i = 1; i < 3; i++)
		{
			BossTaskRollerBingoProgress p = new BossTaskRollerBingoProgress(service.getRace().getId(), i == 1 ? 7 : 511, 5 - i, i == 1 ? 0 : 9, new int[]{4, 5, 6, 7, 8, 9, 0, 0, 0});
			p.setMemberId(i);
			group.onRaceProgress(p);
		}
		shot("13", 1);
		group.rollCard(BingoKind.TEAM, 5);
		Bingo team = service.getTeam();
		for (int i = 0; i < 25; i++)
		{
			team.getCells().get(i).setGoal(GoalType.KILLS);
			team.getCells().get(i).setAmount(20);
		}
		service.adjust(team.getCells().get(0), 4);
		for (int i = 1; i < 3; i++)
		{
			List<Share.Part> parts = List.of(new Share.Part(0, 5 * i, 0, null), new Share.Part(5 + i, 20, 0, null), new Share.Part(11, 8, 0, null));
			BossTaskRollerShare sh = new BossTaskRollerShare(team.getId(), "00000000-0000-0000-0000-00000000000" + i,
				PARTY.getName(i), 1, parts, true);
			sh.setMemberId(i);
			group.onShare(sh);
		}
		shot("15", 1);
		// The same as someone who is not the owner
		service.getOwners().put(new Owners.Owner(PARTY.getCode(), "x", 1, "Friend One", false));
		shot("16", 1);
		shot("17", 2);
		service.finishGroup();
		shot("10", 3);
		shot("11", 4);
	}

	private static void shot(String name, int tab)
	{
		panel.refreshAll();
		panel.showTab(tab);
		JFrame f = new JFrame();
		f.setUndecorated(true);
		f.add(panel);
		f.pack();
		Dimension d = panel.getPreferredSize();
		panel.setSize(d);
		panel.validate();
		BufferedImage img = new BufferedImage(d.width, Math.min(d.height, 640), BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		panel.printAll(g);
		g.dispose();
		f.remove(panel);
		f.dispose();
		try
		{
			ImageIO.write(img, "png", new File(out, name + ".png"));
		}
		catch (Exception e)
		{
			throw new IllegalStateException(e);
		}
	}
}
