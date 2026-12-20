package com.bosstaskroller;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import lombok.Value;
import net.runelite.client.ui.ColorScheme;

/** A list of players and how far they are, with buttons for the owner to correct their kills. */
class PeopleView extends JPanel
{
	private final BiConsumer<Long, Integer> onAdjust;
	private final List<Row> rows = new ArrayList<>();

	@Value
	static class Person
	{
		long member;
		String name;
		String status;
		boolean done;
		boolean adjustable;
	}

	private static class Row extends JPanel
	{
		private final JLabel name = new JLabel();
		private final JLabel status = Ui.text("");
		private Person person;
	}

	PeopleView(BiConsumer<Long, Integer> onAdjust)
	{
		super(new RowLayout(2));
		this.onAdjust = onAdjust;
		setOpaque(false);
	}

	void show(List<Person> people)
	{
		setVisible(!people.isEmpty());
		// Rows stay where they can, as replacing a button in the middle of a click would lose the click
		while (rows.size() > people.size())
		{
			remove(rows.remove(rows.size() - 1));
		}
		for (int i = 0; i < people.size(); i++)
		{
			Person p = people.get(i);
			if (i == rows.size())
			{
				rows.add(new Row());
				add(rows.get(i));
			}
			Row r = rows.get(i);
			if (r.person == null || r.person.isAdjustable() != p.isAdjustable())
			{
				build(r, p.isAdjustable());
			}
			r.person = p;
			r.name.setText(p.getName());
			r.status.setText(p.getStatus());
			r.setBackground(p.isDone() ? Ui.DONE : ColorScheme.DARKER_GRAY_COLOR);
		}
	}

	private void build(Row r, boolean adjustable)
	{
		r.removeAll();
		r.setLayout(new BorderLayout(6, 0));
		r.setBorder(BorderFactory.createEmptyBorder(adjustable ? 2 : 5, 6, adjustable ? 2 : 5, adjustable ? 2 : 6));
		// Names come from other players: never let Swing read them as HTML
		r.name.putClientProperty("html.disable", true);
		r.status.putClientProperty("html.disable", true);
		r.add(r.name, BorderLayout.CENTER);
		JPanel right = new JPanel(new BorderLayout(6, 0));
		right.setOpaque(false);
		right.add(r.status, BorderLayout.CENTER);
		if (adjustable)
		{
			JPanel buttons = new JPanel(new GridLayout(1, 2, 2, 0));
			buttons.setOpaque(false);
			buttons.add(button(r, "-", "Remove a kill from this player", -1));
			buttons.add(button(r, "+", "Give this player a kill", 1));
			right.add(buttons, BorderLayout.EAST);
		}
		r.add(right, BorderLayout.EAST);
	}

	private JButton button(Row r, String text, String tip, int delta)
	{
		JButton b = Ui.button(text, tip);
		b.setPreferredSize(new Dimension(24, 22));
		b.addActionListener(e -> onAdjust.accept(r.person.getMember(), delta));
		return b;
	}
}
