package com.bosstaskroller;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.SwingConstants;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;

/** The bingo tab: a card of small tasks, with details of the square that is picked. */
class BingoPanel extends JPanel
{
	private final TaskService service;
	private final JLabel summary = Ui.heading("");
	private final JPanel card = new JPanel();
	private final List<Square> squares = new ArrayList<>();
	private final JPanel details = Ui.column(6);
	private final JLabel title = Ui.heading("");
	private final JLabel where = Ui.text("");
	private final JProgressBar bar = new JProgressBar(0, 1000);
	private final JPanel controls = new JPanel(new GridLayout(1, 0, 4, 0));
	private final DropsView drops;
	private final JLabel note = Ui.text("");
	private final JComboBox<String> size = new JComboBox<>(new String[]{"3 x 3", "5 x 5"});
	private final JButton roll = Ui.mainButton("");

	private Bingo shown;
	private int picked;
	private boolean confirm;

	private static class Square extends JPanel
	{
		private final JProgressBar bar = new JProgressBar(0, 1000);

		Square(Task t, Boss b, int width)
		{
			super(new BorderLayout());
			JLabel label = new JLabel(target(t), Ui.icon(b, width), SwingConstants.CENTER);
			label.setHorizontalTextPosition(SwingConstants.CENTER);
			label.setVerticalTextPosition(SwingConstants.BOTTOM);
			label.setIconTextGap(1);
			label.setFont(FontManager.getRunescapeSmallFont());
			bar.setPreferredSize(new Dimension(0, 4));
			bar.setBorderPainted(false);
			bar.setBackground(ColorScheme.DARK_GRAY_COLOR);
			add(label, BorderLayout.CENTER);
			add(bar, BorderLayout.SOUTH);
		}

		private static String target(Task t)
		{
			return t.getGoal() == GoalType.UNIQUE ? "drop"
				: t.getGoal() == GoalType.GP ? Boss.shortNumber(t.getAmount()) : "x" + t.getAmount();
		}
	}

	BingoPanel(TaskService service, BiConsumer<JLabel, Drop> itemIcons, Runnable onChange)
	{
		super(new RowLayout(6));
		this.service = service;
		drops = new DropsView(itemIcons);
		setOpaque(false);
		card.setOpaque(false);

		Ui.style(bar);
		JButton less = Ui.button("-1", "Remove a kill");
		JButton more = Ui.button("+1", "Add a kill");
		less.addActionListener(e -> adjust(-1, onChange));
		more.addActionListener(e -> adjust(1, onChange));
		controls.setOpaque(false);
		controls.add(less);
		controls.add(more);
		details.add(title);
		details.add(where);
		details.add(bar);
		details.add(controls);
		details.add(drops);

		roll.addActionListener(e -> roll(onChange));
		add(summary);
		add(card);
		add(details);
		add(note);
		add(size);
		add(roll);
	}

	private void adjust(int delta, Runnable onChange)
	{
		service.adjust(shown.getCells().get(picked), delta);
		onChange.run();
	}

	private void roll(Runnable onChange)
	{
		Bingo b = service.getBingo();
		if (b != null && !b.isComplete() && b.getCells().stream().anyMatch(Task::isStarted) && !confirm)
		{
			confirm = true;
		}
		else
		{
			confirm = false;
			service.rollBingo(size.getSelectedIndex() == 0 ? 3 : 5);
		}
		onChange.run();
	}

	void refresh()
	{
		Bingo b = service.getBingo();
		if (b != shown)
		{
			shown = b;
			picked = 0;
			build();
		}
		boolean has = b != null;
		summary.setVisible(has);
		card.setVisible(has);
		details.setVisible(has);
		roll.setText(confirm ? "Drop it and make new" : has ? "New card" : "Make a bingo card");
		roll.setEnabled(service.getStore().isReady() && !service.getPool().isEmpty());
		String n = !service.getStore().isReady() ? "Log in to make a card. Each account has its own."
			: confirm ? "You have progress on this card. Click again to drop it."
			: has ? "" : "Every square is a boss task. They all count at the same time, so finish them in any order.";
		note.setText(Ui.wrapped(n));
		note.setVisible(!n.isEmpty());
		if (!has)
		{
			return;
		}

		int lines = b.getLines();
		summary.setText(b.getDone() + " of " + b.getCells().size() + " done, " + lines + (lines == 1 ? " line" : " lines"));
		for (int i = 0; i < squares.size(); i++)
		{
			Task t = b.getCells().get(i);
			Square s = squares.get(i);
			TaskView.fill(s.bar, t);
			s.bar.setString("");
			s.setBackground(t.isComplete() ? Ui.DONE : ColorScheme.DARKER_GRAY_COLOR);
			s.setBorder(BorderFactory.createLineBorder(i == picked ? Ui.YELLOW : s.getBackground()));
		}
		Task t = b.getCells().get(picked);
		Boss boss = service.boss(t);
		title.setText(Ui.wrapped(service.describe(t)));
		where.setText(boss.getWhere());
		TaskView.fill(bar, t);
		controls.setVisible(t.getGoal() == GoalType.KILLS);
		drops.show(t, boss);
	}

	private void build()
	{
		card.removeAll();
		squares.clear();
		if (shown == null)
		{
			return;
		}
		int n = shown.getSize();
		size.setSelectedIndex(n == 3 ? 0 : 1);
		card.setLayout(new GridLayout(n, n, 2, 2));
		for (int i = 0; i < shown.getCells().size(); i++)
		{
			Task t = shown.getCells().get(i);
			Square s = new Square(t, service.boss(t), n == 3 ? 62 : 36);
			s.setToolTipText(service.describe(t));
			int index = i;
			s.addMouseListener(new MouseAdapter()
			{
				@Override
				public void mousePressed(MouseEvent e)
				{
					picked = index;
					refresh();
					revalidate();
					repaint();
				}
			});
			squares.add(s);
			card.add(s);
		}
	}
}
