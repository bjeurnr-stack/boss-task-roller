package com.bosstaskroller;

import java.awt.Dimension;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.util.Map;
import java.util.function.BiConsumer;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;

/** The group tab: one task for everyone in the RuneLite party. */
class GroupPanel extends JPanel
{
	private final TaskService service;
	private final GroupService group;
	private final TaskView view;

	private final JPanel outside = Ui.column(6);
	private final JPanel inside = Ui.column(6);
	private final JLabel code = Ui.text("");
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
		outside.add(Ui.text(Ui.wrapped("Roll one boss task for the whole group. Everyone has to complete it on their own. "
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
		inside.add(Ui.pair(copy, leave));

		roll.addActionListener(e ->
		{
			if (group.isTaskOpen() && !confirm)
			{
				confirm = true;
			}
			else
			{
				confirm = false;
				group.roll();
			}
			onChange.run();
		});

		add(outside);
		add(inside);
		add(view.getTop());
		add(members);
		add(note);
		add(roll);
		add(view.getBottom());
	}

	void refresh()
	{
		boolean in = group.getParty().isInParty();
		Task t = service.getGroup();
		outside.setVisible(!in);
		inside.setVisible(in);
		code.setText(in ? Ui.wrapped("Party code: " + Ui.escape(group.getParty().getCode())) : "");

		// In a party it stays, so the others can see you are done
		view.setFinishable(!in);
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
			Map<String, BossTaskRollerProgress> others = group.getMembers();
			long done = others.values().stream().filter(BossTaskRollerProgress::isComplete).count() + (t.isComplete() ? 1 : 0);
			members.add(Ui.heading("Done: " + done + " of " + (others.size() + 1)));
			members.add(Ui.row("You", t.status(), t.isComplete()));
			for (Map.Entry<String, BossTaskRollerProgress> m : others.entrySet())
			{
				members.add(Ui.row(m.getKey(), group.describe(m.getValue()), m.getValue().isComplete()));
			}
		}
		members.setVisible(t != null && in);

		confirm &= group.isTaskOpen();
		boolean ready = service.getStore().isReady();
		String n = !in ? (t != null ? "You're not in a party. Your own progress still counts." : "")
			: !ready ? "Log in to roll for the group."
			: confirm ? "Not everyone is done yet. Click again to give the whole group a new task."
			: t == null ? "Everyone in the party gets the same task. Each of you has to complete it."
			: "";
		note.setText(Ui.wrapped(n));
		note.setVisible(!n.isEmpty());
		roll.setVisible(in);
		roll.setEnabled(ready && !service.getPool().isEmpty());
		roll.setText(confirm ? "Roll it anyway" : t == null ? "Roll for the group" : "Roll a new group task");
	}
}
