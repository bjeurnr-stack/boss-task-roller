package com.bosstaskroller;

import com.google.gson.Gson;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import javax.imageio.ImageIO;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import net.runelite.client.ui.laf.RuneLiteLAF;

/** Draws the side panel to pictures, without the game: gradlew preview */
public class PanelPreview
{
	private static BossTaskPanel panel;
	private static TaskService service;

	public static void main(String[] args) throws Exception
	{
		File out = new File(args[0]);
		Gson gson = new Gson();
		FakeStore store = new FakeStore();
		SwingUtilities.invokeAndWait(() ->
		{
			RuneLiteLAF.setup();
			try
			{
				service = new TaskService(BossTaskRollerPlugin.loadBosses(gson), gson, store, new Random(3));
			}
			catch (Exception e)
			{
				throw new IllegalStateException(e);
			}
			panel = new BossTaskPanel(service, (label, d) -> label.setText("" + d.getQuantity()), () -> { });
		});
		Thread.sleep(1500);
		SwingUtilities.invokeAndWait(() ->
		{
			shot(out, "1-empty", 0);
			shot(out, "2-bosses", 1);
			Set<String> keep = service.getBosses().stream().map(Boss::getId)
				.filter(i -> !i.equals("duke-sucellus")).collect(Collectors.toSet());
			store.saveExcluded(keep);
			service.reload();
			service.roll();
			for (int i = 0; i < 4; i++)
			{
				service.onLoot("Duke Sucellus", 758, 1, List.of(new Drop(i, "Dragon platelegs", 3, 480000), new Drop(9, "Runite ore", 12, 120000),
					new Drop(10 + i, "Uncut ruby", 62, 64480)));
			}
			panel.refreshAll();
			shot(out, "3-task", 0);
			service.finish();
			store.saveExcluded(service.getBosses().stream().map(Boss::getId).filter(i -> !i.equals("barrows")).collect(Collectors.toSet()));
			service.reload();
			service.roll();
			service.adjust(500);
			service.finish();
			store.saveExcluded(service.getBosses().stream().map(Boss::getId).filter(i -> !i.equals("toa-expert")).collect(Collectors.toSet()));
			service.reload();
			service.roll();
			service.adjust(500);
			panel.refreshAll();
			shot(out, "4-done", 0);
			shot(out, "5-log", 2);
		});
		System.exit(0);
	}

	private static void shot(File dir, String name, int tab)
	{
		panel.showTab(tab);
		JFrame f = new JFrame();
		f.setUndecorated(true);
		f.add(panel);
		f.pack();
		Dimension d = panel.getPreferredSize();
		int h = Math.min(d.height, 900);
		panel.setSize(d);
		panel.validate();
		BufferedImage img = new BufferedImage(d.width, h, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		panel.printAll(g);
		g.dispose();
		f.remove(panel);
		f.dispose();
		try
		{
			ImageIO.write(img, "png", new File(dir, name + ".png"));
		}
		catch (Exception e)
		{
			throw new IllegalStateException(e);
		}
	}
}
