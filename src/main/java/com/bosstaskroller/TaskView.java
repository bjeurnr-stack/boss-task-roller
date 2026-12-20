package com.bosstaskroller;

import java.awt.Dimension;
import java.awt.GridLayout;
import java.util.function.BiConsumer;
import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.SwingConstants;
import lombok.Getter;
import lombok.Setter;
import net.runelite.client.ui.FontManager;
import net.runelite.client.util.LinkBrowser;

/** One task with its picture, progress, buttons and drops. Used for the own task and the group's. */
class TaskView
{
	private final TaskService service;
	/** Picture, progress and buttons. */
	@Getter
	private final JPanel top = Ui.column(6);
	/** Drops and the wiki link. */
	@Getter
	private final JPanel bottom = Ui.column(6);

	private final JLabel picture = new JLabel("", SwingConstants.CENTER);
	private final JLabel title = new JLabel("", SwingConstants.CENTER);
	private final JLabel where = new JLabel("", SwingConstants.CENTER);
	private final JProgressBar bar = new JProgressBar(0, 1000);
	private final JPanel controls = new JPanel(new GridLayout(1, 0, 4, 0));
	private final JButton clock = Ui.button("Start", "Start or pause the clock");
	private final JButton less = Ui.button("-1", "Remove a kill");
	private final JButton more = Ui.button("+1", "Add a kill");
	private final JButton finish = Ui.button("Finish", "Move this task to the log");
	private final DropsView drops;

	/** Whether the player can put the task away. */
	@Setter
	private boolean finishable = true;
	/** Whether the player can correct the kills. */
	@Setter
	private boolean adjustable = true;
	private Task task;
	private Boss pictured;

	TaskView(TaskService service, BiConsumer<JLabel, Drop> itemIcons, Runnable onChange, Runnable onFinish)
	{
		this.service = service;
		drops = new DropsView(itemIcons);

		JPanel card = Ui.column(4);
		card.setOpaque(true);
		card.setBackground(Ui.PAPER);
		card.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createLineBorder(new java.awt.Color(0x5F5140), 2), BorderFactory.createEmptyBorder(8, 2, 8, 2)));
		picture.setPreferredSize(new Dimension(0, 150));
		title.setFont(FontManager.getRunescapeBoldFont());
		title.setForeground(Ui.RED);
		where.setFont(FontManager.getRunescapeSmallFont());
		where.setForeground(Ui.BROWN);
		card.add(picture);
		card.add(title);
		card.add(where);

		Ui.style(bar);

		controls.setOpaque(false);
		clock.addActionListener(e ->
		{
			service.setRunning(task, !task.isRunning());
			onChange.run();
		});
		less.addActionListener(e ->
		{
			service.adjust(task, -1);
			onChange.run();
		});
		more.addActionListener(e ->
		{
			service.adjust(task, 1);
			onChange.run();
		});
		finish.addActionListener(e -> onFinish.run());

		JButton wiki = Ui.button("Wiki guide", "Open this boss on the wiki");
		wiki.addActionListener(e -> LinkBrowser.browse("https://oldschool.runescape.wiki/?search=" + service.boss(task).getName()
			.replaceAll(" \\(awakened\\)| spawns$| chests$|: (Challenge|Hard|Expert) Mode", "").replace(" ", "+")));

		top.add(card);
		top.add(bar);
		top.add(controls);
		bottom.add(drops);
		bottom.add(wiki);
	}

	/** Shows only a picture and a line of text. */
	void showBoss(Boss b, String text)
	{
		setPicture(b);
		title.setText(Ui.centered(text));
		where.setText(" ");
		bar.setVisible(false);
		controls.setVisible(false);
		bottom.setVisible(false);
	}

	private void setPicture(Boss b)
	{
		if (b != pictured)
		{
			pictured = b;
			picture.setIcon(new ImageIcon(Ui.image(b)));
		}
	}

	void showTask(Task t)
	{
		task = t;
		Boss b = service.boss(t);
		setPicture(b);
		title.setText(Ui.centered(service.describe(t)));
		where.setText(b.getWhere());
		fill(bar, t);

		controls.removeAll();
		if (t.getGoal() == GoalType.TIME)
		{
			controls.add(clock);
		}
		if (adjustable && t.getGoal() != GoalType.GP)
		{
			controls.add(less);
			controls.add(more);
		}
		if (finishable)
		{
			controls.add(finish);
		}
		clock.setEnabled(!t.isComplete());
		clock.setText(t.isRunning() ? "Pause" : "Start");
		less.setEnabled(t.getKills() > 0);
		more.setEnabled(t.getGoal() != GoalType.KILLS || !t.isComplete());
		drops.show(t, b);

		bar.setVisible(true);
		controls.setVisible(controls.getComponentCount() > 0);
		bottom.setVisible(true);
	}

	static void fill(JProgressBar bar, Task t)
	{
		double part = t.getGoal() == GoalType.TIME
			? (double) t.getElapsed() / (t.getAmount() * Task.MINUTE)
			: (double) t.getDone() / t.getAmount();
		bar.setValue((int) (Math.min(1, part) * 1000));
		bar.setString(t.status());
		bar.setForeground(t.isComplete() ? Ui.DONE : Ui.BAR);
	}
}
