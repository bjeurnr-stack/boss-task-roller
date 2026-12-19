package com.bosstaskroller;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.util.Map;
import java.util.function.BiConsumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import net.runelite.client.ui.ColorScheme;

/** The group tab: one task for everyone in the RuneLite party. */
class GroupPanel extends JPanel
{
	private final TaskService service;
	private final GroupService group;
	private final TaskView view;

	private final JPanel outside = Ui.column(6);
	private final JPanel inside = Ui.column(6);
	private final JLabel code = Ui.text("");
	private final JPanel offer = Ui.column(6);
	private final JLabel offerText = Ui.text("");
	private final JPanel members = Ui.column(2);
	private final JLabel note = Ui.text("");
	private final JButton roll = Ui.mainButton("");
	private boolean confirm;

	GroupPanel(TaskService service, GroupService group, BiConsumer<JLabel, Drop> itemIcons, Runnable onChange)
	{
		super(new RowLayout(6));
		this.service = service;
		this.group = group;
		setOpaque(false);
		Runnable progress = () ->
		{
			group.sendProgress();
			onChange.run();
		};
		view = new TaskView(service, itemIcons, progress, () ->
		{
			service.finishGroup();
			onChange.run();
		});

		JButton create = Ui.button("Make a party", "Starts a RuneLite party with a new code");
		create.addActionListener(e -> group.getParty().create());
		JTextField field = new JTextField();
		field.setPreferredSize(new Dimension(0, 28));
		JButton join = Ui.button("Join with this code", null);
		Runnable doJoin = () ->
		{
			String c = field.getText().trim();
			if (!c.isEmpty())
			{
				group.getParty().join(c);
			}
		};
		join.addActionListener(e -> doJoin.run());
		field.addActionListener(e -> doJoin.run());
		outside.add(Ui.text(Ui.wrapped("Get the same boss task as your friends and see how far everyone is. "
			+ "One of you makes a RuneLite party and gives the code to the others.")));
		outside.add(create);
		outside.add(Ui.text("Party code from a friend"));
		outside.add(field);
		outside.add(join);

		JButton copy = Ui.button("Copy code", "Give this to your friends");
		copy.addActionListener(e -> Toolkit.getDefaultToolkit().getSystemClipboard()
			.setContents(new StringSelection(group.getParty().getCode()), null));
		JButton leave = Ui.button("Leave party", null);
		leave.addActionListener(e -> group.getParty().leave());
		inside.add(code);
		inside.add(pair(copy, leave));

		JButton yes = Ui.button("Accept", null);
		JButton no = Ui.button("Not now", null);
		yes.addActionListener(e ->
		{
			group.accept();
			onChange.run();
		});
		no.addActionListener(e ->
		{
			group.decline();
			onChange.run();
		});
		offer.setOpaque(true);
		offer.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		offer.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createLineBorder(Ui.YELLOW), BorderFactory.createEmptyBorder(6, 6, 6, 6)));
		offer.add(offerText);
		offer.add(pair(yes, no));

		roll.addActionListener(e ->
		{
			Task t = service.getGroup();
			if (t != null && t.isStarted() && !t.isComplete() && !confirm)
			{
				confirm = true;
			}
			else
			{
				confirm = false;
				if (t != null && t.isComplete())
				{
					service.finishGroup();
				}
				group.roll();
			}
			onChange.run();
		});

		add(outside);
		add(inside);
		add(offer);
		add(view.getTop());
		add(members);
		add(note);
		add(roll);
		add(view.getBottom());
	}

	private static JPanel pair(JButton a, JButton b)
	{
		JPanel p = new JPanel(new GridLayout(1, 2, 4, 0));
		p.setOpaque(false);
		p.add(a);
		p.add(b);
		return p;
	}

	boolean hasOffer()
	{
		return group.getOffer() != null;
	}

	void refresh()
	{
		boolean in = group.getParty().isInParty();
		Task t = service.getGroup();
		outside.setVisible(!in);
		inside.setVisible(in);
		code.setText(in ? Ui.wrapped("Party code: " + Ui.escape(group.getParty().getCode())) : "");

		GroupService.Offer o = group.getOffer();
		offer.setVisible(o != null);
		if (o != null)
		{
			offerText.setText("<html><body style='width:136px'>" + Ui.escape(o.getFrom()) + " rolled a group task:<br><font color='#FFFFFF'>"
				+ service.describe(o.getTask()) + "</font>" + (t != null ? "<br>It replaces your current group task." : ""));
		}

		view.getTop().setVisible(t != null);
		if (t != null)
		{
			view.showTask(t);
		}
		else
		{
			view.getBottom().setVisible(false);
		}

		members.removeAll();
		if (t != null && in)
		{
			members.add(Ui.heading("Your group"));
			members.add(member("You", t.status(), t.isComplete()));
			for (Map.Entry<String, BossTaskRollerProgress> m : group.getMembers().entrySet())
			{
				members.add(member(m.getKey(), group.describe(m.getValue()), m.getValue().isComplete()));
			}
		}
		members.setVisible(t != null && in);

		boolean ready = service.getStore().isReady();
		String n = !in ? (t != null ? "You're not in a party. Your own progress still counts." : "")
			: !ready ? "Log in to roll for the group."
			: confirm ? "You have progress on this task. Click again to drop it for a new one."
			: "";
		note.setText(Ui.wrapped(n));
		note.setVisible(!n.isEmpty());
		roll.setVisible(in);
		roll.setEnabled(ready && !service.getPool().isEmpty());
		roll.setText(confirm ? "Drop it and roll" : t == null ? "Roll for the group" : "Roll a new group task");
	}

	private static JPanel member(String name, String status, boolean done)
	{
		JPanel row = new JPanel(new BorderLayout(6, 0));
		row.setBackground(done ? Ui.DONE : ColorScheme.DARKER_GRAY_COLOR);
		row.setBorder(BorderFactory.createEmptyBorder(5, 6, 5, 6));
		JLabel n = new JLabel();
		// Names come from other players: never let Swing read them as HTML
		n.putClientProperty("html.disable", true);
		n.setText(name);
		row.add(n, BorderLayout.WEST);
		row.add(Ui.text(status), BorderLayout.EAST);
		return row;
	}
}
