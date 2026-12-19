package com.bosstaskroller;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.SwingConstants;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;

/** The bingo tab: the own card or the group's race, with details of the square that is picked. */
class BingoPanel extends JPanel
{
	private final TaskService service;
	private final GroupService group;
	private final JButton own = Ui.button("My card", "Only for you");
	private final JButton shared = Ui.button("Group race", "The same card for everyone in your party");
	private final JPanel switcher = Ui.pair(own, shared);
	private final JPanel standings = Ui.column(2);
	private final JLabel summary = Ui.heading("");
	private final JPanel card = new JPanel();
	private final List<Square> squares = new ArrayList<>();
	private final JPanel details = Ui.column(6);
	private final JLabel title = Ui.heading("");
	private final JLabel where = Ui.text("");
	private final JLabel doneBy = Ui.text("");
	private final JProgressBar bar = new JProgressBar(0, 1000);
	private final JPanel controls = new JPanel(new GridLayout(1, 0, 4, 0));
	private final DropsView drops;
	private final JLabel note = Ui.text("");
	private final JComboBox<String> size = new JComboBox<>(new String[]{"3 x 3", "5 x 5"});
	private final JButton roll = Ui.mainButton("");

	private boolean race;
	private Bingo lastRace;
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

	BingoPanel(TaskService service, GroupService group, BiConsumer<JLabel, Drop> itemIcons, Runnable onChange)
	{
		super(new RowLayout(6));
		this.service = service;
		this.group = group;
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
		details.add(doneBy);
		details.add(bar);
		details.add(controls);
		details.add(drops);

		roll.addActionListener(e -> roll(onChange));
		own.addActionListener(e -> show(false, onChange));
		shared.addActionListener(e -> show(true, onChange));
		add(switcher);
		add(standings);
		add(summary);
		add(card);
		add(details);
		add(note);
		add(size);
		add(roll);
	}

	private void show(boolean group, Runnable onChange)
	{
		race = group;
		confirm = false;
		onChange.run();
	}

	private void adjust(int delta, Runnable onChange)
	{
		service.adjust(shown.getCells().get(picked), delta);
		if (race)
		{
			group.sendRaceProgress();
		}
		onChange.run();
	}

	private void roll(Runnable onChange)
	{
		int n = size.getSelectedIndex() == 0 ? 3 : 5;
		if (isOpen() && !confirm)
		{
			confirm = true;
		}
		else
		{
			confirm = false;
			if (!race)
			{
				service.rollBingo(n);
			}
			else if (group.getParty().isInParty())
			{
				group.rollRace(n);
			}
			else
			{
				service.setRace(null);
			}
		}
		onChange.run();
	}

	/** Whether there is something to lose on the card that is shown. */
	private boolean isOpen()
	{
		Bingo b = race ? service.getRace() : service.getBingo();
		return race && group.getParty().isInParty() ? group.isRaceOpen() : b != null && b.isStarted() && !b.isComplete();
	}

	void refresh()
	{
		boolean in = group.getParty().isInParty();
		if (service.getRace() != lastRace)
		{
			// Show a new race right away
			lastRace = service.getRace();
			race = lastRace != null && in;
		}
		race &= in || lastRace != null;
		switcher.setVisible(in || lastRace != null);
		paint(own, !race);
		paint(shared, race);

		Bingo b = race ? lastRace : service.getBingo();
		if (b != shown)
		{
			shown = b;
			picked = 0;
			build();
		}
		boolean has = b != null;
		confirm &= isOpen();
		summary.setVisible(has);
		card.setVisible(has);
		details.setVisible(has);
		boolean remove = race && !in;
		size.setVisible(!remove);
		roll.setText(race ? (remove ? (confirm ? "Yes, remove it" : "Remove this card")
			: confirm ? "Start a new one anyway" : has ? "New group race" : "Start a group race")
			: confirm ? "Drop it and make new" : has ? "New card" : "Make a bingo card");
		roll.setEnabled(service.getStore().isReady() && (remove || !service.getPool().isEmpty()));
		String n = !service.getStore().isReady() ? "Log in to make a card. Each account has its own."
			: remove ? (confirm ? "Your squares will be lost. Click again to remove the card."
				: "You're not in a party. Your squares still count, and your group sees them when you're back.")
			: confirm ? (race ? "This race isn't over. Click again to give the whole group a new card."
				: "You have progress on this card. Click again to drop it.")
			: has ? "" : race ? "Everyone in the party gets the same card and fills in their own. Who gets the first line, and who finishes the card first?"
			: "Every square is a boss task. They all count at the same time, so finish them in any order.";
		note.setText(Ui.wrapped(n));
		note.setVisible(!n.isEmpty());
		List<GroupService.Standing> players = race ? group.getStandings() : List.of();
		showStandings(players);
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
		String names = players.stream().filter(p -> p.has(picked)).map(GroupService.Standing::getName).collect(Collectors.joining(", "));
		doneBy.setText(Ui.wrapped("Done by: " + Ui.escape(names)));
		doneBy.setVisible(!names.isEmpty());
	}

	private static void paint(JButton b, boolean on)
	{
		b.setBackground(on ? Ui.PAPER : ColorScheme.DARKER_GRAY_COLOR);
		b.setForeground(on ? Ui.BROWN : ColorScheme.LIGHT_GRAY_COLOR);
	}

	private void showStandings(List<GroupService.Standing> players)
	{
		standings.removeAll();
		standings.setVisible(!players.isEmpty());
		if (players.isEmpty())
		{
			return;
		}
		GroupService.Standing first = GroupService.firstLine(players);
		boolean won = players.get(0).getCardAt() > 0;
		standings.add(prize("First line", first));
		standings.add(prize("Full card", won ? players.get(0) : null));
		for (GroupService.Standing p : players)
		{
			standings.add(Ui.row(p.getName(), p.getDone() + " / " + shown.getCells().size() + ", "
				+ p.getLines() + (p.getLines() == 1 ? " line" : " lines"), p.getCardAt() > 0));
		}
	}

	private static JLabel prize(String what, GroupService.Standing winner)
	{
		JLabel l = Ui.text(what + ": " + (winner == null ? "nobody yet" : winner.getName()));
		l.setForeground(winner == null ? ColorScheme.LIGHT_GRAY_COLOR : Ui.YELLOW);
		return l;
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
