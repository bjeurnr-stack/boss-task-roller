package com.bosstaskroller;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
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

/** The bingo tab: the own card, the team's or the race, with details of the square that is picked. */
class BingoPanel extends JPanel
{
	private final TaskService service;
	private final GroupService group;
	private final Map<BingoKind, JButton> kinds = new EnumMap<>(BingoKind.class);
	private final JLabel firstLine = Ui.text("");
	private final JLabel fullCard = Ui.text("");
	private final PeopleView standings = new PeopleView((m, d) -> { });
	private final JLabel summary = Ui.heading("");
	private final JPanel card = new JPanel();
	private final List<Square> squares = new ArrayList<>();
	private final JPanel details = Ui.column(6);
	private final JLabel title = Ui.heading("");
	private final JLabel where = Ui.text("");
	private final JLabel others = Ui.heading("");
	private final PeopleView people;
	private final JProgressBar bar = new JProgressBar(0, 1000);
	private final JPanel controls = new JPanel(new GridLayout(1, 0, 4, 0));
	private final DropsView drops;
	private final JLabel note = Ui.text("");
	private final JComboBox<String> size = new JComboBox<>(new String[]{"3 x 3", "5 x 5"});
	private final JButton roll = Ui.mainButton("");

	private BingoKind kind = BingoKind.OWN;
	private final Map<BingoKind, Bingo> last = new EnumMap<>(BingoKind.class);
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
		people = new PeopleView((member, delta) -> group.adjust(member, kind, picked, delta));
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
		details.add(others);
		details.add(people);
		details.add(drops);

		roll.addActionListener(e -> roll(onChange));
		JPanel switcher = new JPanel(new GridLayout(1, 0, 2, 0));
		switcher.setOpaque(false);
		for (BingoKind k : BingoKind.values())
		{
			JButton b = Ui.button(k.getTitle(), k.getHelp());
			b.addActionListener(e ->
			{
				kind = k;
				confirm = false;
				onChange.run();
			});
			kinds.put(k, b);
			switcher.add(b);
		}
		add(switcher);
		add(firstLine);
		add(fullCard);
		add(standings);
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
		group.sendChanges();
		onChange.run();
	}

	private void roll(Runnable onChange)
	{
		int n = size.getSelectedIndex() == 0 ? 3 : 5;
		if (group.isCardOpen(kind) && !confirm)
		{
			confirm = true;
		}
		else
		{
			confirm = false;
			if (kind == BingoKind.OWN)
			{
				service.rollBingo(n);
			}
			else if (group.getParty().isInParty())
			{
				group.rollCard(kind, n);
			}
			else
			{
				service.setBingo(kind, null);
			}
		}
		onChange.run();
	}

	void refresh()
	{
		boolean in = group.getParty().isInParty();
		for (BingoKind k : new BingoKind[]{BingoKind.RACE, BingoKind.TEAM})
		{
			if (service.getBingo(k) != last.get(k))
			{
				// Show a new card of the group right away
				last.put(k, service.getBingo(k));
				kind = last.get(k) != null && in ? k : kind;
			}
		}
		kinds.forEach((k, button) ->
		{
			button.setBackground(k == kind ? Ui.PAPER : ColorScheme.DARKER_GRAY_COLOR);
			button.setForeground(k == kind ? Ui.BROWN : ColorScheme.LIGHT_GRAY_COLOR);
		});

		Bingo b = service.getBingo(kind);
		if (b != shown)
		{
			shown = b;
			picked = 0;
			build();
		}
		boolean has = b != null;
		confirm &= group.isCardOpen(kind);
		summary.setVisible(has);
		card.setVisible(has);
		details.setVisible(has);

		boolean mine = kind == BingoKind.OWN;
		boolean remove = !mine && !in;
		boolean canRoll = mine || group.isOwner();
		size.setVisible(canRoll);
		roll.setVisible(canRoll || remove && has);
		String name = mine ? "card" : kind == BingoKind.TEAM ? "team card" : "race";
		roll.setText(remove ? (confirm ? "Yes, remove it" : "Remove this card")
			: confirm ? "Drop it and make new" : has ? "New " + name : mine ? "Make a bingo card" : "Start a " + name);
		roll.setEnabled(service.getStore().isReady() && (remove || !service.getPool().isEmpty()));
		String n = note(has, in, canRoll);
		note.setText(Ui.wrapped(n));
		note.setVisible(!n.isEmpty());
		showEveryone();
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
		controls.setVisible(t.getGoal() == GoalType.KILLS && (mine || group.canAdjust(b.getParty())));
		drops.show(t, boss);
		List<PeopleView.Person> on = mine ? List.of() : kind == BingoKind.TEAM ? helpers(b, t) : racers(t);
		others.setText(kind == BingoKind.TEAM ? "Who did what" : "The others");
		others.setVisible(!on.isEmpty());
		people.show(on);
	}

	private String note(boolean has, boolean in, boolean canRoll)
	{
		if (!service.getStore().isReady())
		{
			return "Log in to make a card. Each account has its own.";
		}
		if (kind == BingoKind.OWN)
		{
			return confirm ? "You have progress on this card. Click again to drop it."
				: has ? "" : "Every square is a boss task. They all count at the same time, so finish them in any order.";
		}
		boolean team = kind == BingoKind.TEAM;
		if (!in)
		{
			return !has ? (team ? "Fill in one bingo card together with your friends. " : "Race your friends on the same bingo card. ")
				+ "Make a party in the Group tab, or join one with a code."
				: confirm ? "Your squares will be lost. Click again to remove the card."
				: "You're not in a party. What you do still counts, and the others see it when you're back.";
		}
		if (confirm)
		{
			return team ? "Your team has progress on this card. Click again to drop it for everyone."
				: "This race isn't over. Click again to give the whole group a new card.";
		}
		String what = has ? "" : team ? "Everyone in the party works on the same card, and everything you do adds up. "
			: "Everyone in the party gets the same card and fills in their own. Who gets the first line, and who finishes the card first? ";
		return canRoll ? what : what + who(group.getOwnerName(), "start a new card");
	}

	/** Tells who has to do something only the owner can. */
	static String who(String owner, String what)
	{
		return owner == null ? "This party has no owner yet. Choose one in the Group tab."
			: "Only the owner, " + Ui.escape(owner) + ", can " + what + ".";
	}

	/** The list above the card. */
	private void showEveryone()
	{
		List<PeopleView.Person> list = new ArrayList<>();
		boolean race = kind == BingoKind.RACE && shown != null;
		firstLine.setVisible(race);
		fullCard.setVisible(race);
		if (race)
		{
			List<GroupService.Standing> players = group.getStandings();
			prize(firstLine, "First line", GroupService.firstLine(players));
			prize(fullCard, "Full card", players.get(0).getCardAt() > 0 ? players.get(0) : null);
			players.forEach(p -> list.add(new PeopleView.Person(p.getMember(), p.getName(), p.getDone() + " / " + shown.getCells().size()
				+ ", " + p.getLines() + (p.getLines() == 1 ? " line" : " lines"), p.getCardAt() > 0, false)));
		}
		else if (kind == BingoKind.TEAM && shown != null)
		{
			shown.getShares().forEach((player, s) -> list.add(new PeopleView.Person(0, player.equals(shown.getPlayer()) ? "You" : s.getName(),
				Task.kills(s.getKills()), false, false)));
		}
		standings.show(list);
	}

	private static void prize(JLabel l, String what, GroupService.Standing winner)
	{
		l.setText(what + ": " + (winner == null ? "nobody yet" : winner.getName()));
		l.setForeground(winner == null ? ColorScheme.LIGHT_GRAY_COLOR : Ui.YELLOW);
	}

	/** How far the others in the race are with the picked square. */
	private List<PeopleView.Person> racers(Task t)
	{
		return group.getStandings().stream().filter(p -> !p.isMe()).map(p ->
		{
			int kills = p.getKills(picked);
			boolean done = p.has(picked);
			return new PeopleView.Person(p.getMember(), p.getName(), t.getGoal() == GoalType.KILLS && kills >= 0
				? Math.min(kills, t.getAmount()) + " / " + t.getAmount() : done ? "Done" : "Not yet", done,
				t.getGoal() == GoalType.KILLS && group.isOwner());
		}).collect(Collectors.toList());
	}

	/** What everyone on the team did for the picked square. */
	private List<PeopleView.Person> helpers(Bingo b, Task t)
	{
		List<PeopleView.Person> list = new ArrayList<>();
		b.getShares().forEach((player, s) -> s.getParts().stream().filter(p -> p.getSquare() == picked).forEach(p ->
			list.add(new PeopleView.Person(0, player.equals(b.getPlayer()) ? "You" : s.getName(),
				p.getUnique() != null ? p.getUnique() : t.getGoal() == GoalType.GP ? Boss.shortNumber(p.getValue()) + " gp"
					: Task.kills(p.getKills()), p.getUnique() != null, false))));
		return list;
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
