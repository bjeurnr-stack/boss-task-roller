package com.bosstaskroller;

import java.awt.Dimension;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.util.ArrayList;
import java.util.List;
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
	private final JLabel owner = Ui.text("");
	private final JButton claim = Ui.button("Become the owner", "The owner rolls for the group and corrects kills");
	private final JLabel done = Ui.heading("");
	private final PeopleView members;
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
			group.sendChanges();
			onChange.run();
		};
		view = new TaskView(service, itemIcons, progress, () ->
		{
			service.finishGroup();
			onChange.run();
		});

		members = new PeopleView((member, delta) -> group.adjust(member, null, -1, delta));

		JButton create = Ui.button("Make a party", "Starts a RuneLite party with a new code. You will be the owner.");
		create.addActionListener(e -> group.createParty());
		JTextField field = new JTextField();
		field.setPreferredSize(new Dimension(0, 28));
		JButton join = Ui.button("Join with this code", null);
		Runnable doJoin = () ->
		{
			String c = field.getText().trim();
			if (!c.isEmpty())
			{
				group.joinParty(c);
			}
		};
		join.addActionListener(e -> doJoin.run());
		field.addActionListener(e -> doJoin.run());
		outside.add(Ui.text(Ui.wrapped("Roll one boss task for the whole group. Everyone has to complete it on their own. "
			+ "One of you makes a party and gives the code to the others. That player is the owner: only they can roll for the group and change kills.")));
		outside.add(create);
		outside.add(Ui.text("Party code from a friend"));
		outside.add(field);
		outside.add(join);

		JButton copy = Ui.button("Copy code", "Give this to your friends");
		copy.addActionListener(e -> Toolkit.getDefaultToolkit().getSystemClipboard()
			.setContents(new StringSelection(group.getParty().getCode()), null));
		JButton leave = Ui.button("Leave party", null);
		leave.addActionListener(e -> group.getParty().leave());
		claim.addActionListener(e ->
		{
			group.becomeOwner();
			onChange.run();
		});
		inside.add(code);
		inside.add(owner);
		inside.add(Ui.pair(copy, leave));
		inside.add(claim);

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
		add(done);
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

		String ownerName = group.getOwnerName();
		owner.setText(Ui.wrapped(ownerName == null ? "This party has no owner yet. Only the owner can roll for the group and change kills."
			: "Owner: " + Ui.escape(ownerName)));
		claim.setVisible(in && ownerName == null);

		// In a party it stays, so the others can see you are done
		view.setFinishable(!in);
		view.setAdjustable(group.canAdjust(service.getGroupParty()));
		view.getTop().setVisible(t != null);
		if (t != null)
		{
			view.showTask(t);
		}
		else
		{
			view.getBottom().setVisible(false);
		}

		List<PeopleView.Person> people = new ArrayList<>();
		if (t != null && in)
		{
			people.add(new PeopleView.Person(0, "You", t.status(), t.isComplete(), false));
			boolean adjustable = group.isOwner() && t.getGoal() != GoalType.GP;
			group.getMembers().forEach(m -> people.add(new PeopleView.Person(m.getId(), m.getName(),
				group.describe(m.getProgress()), m.getProgress().isComplete(), adjustable)));
			done.setText("Done: " + people.stream().filter(PeopleView.Person::isDone).count() + " of " + people.size());
		}
		done.setVisible(!people.isEmpty());
		members.show(people);

		confirm &= group.isTaskOpen();
		boolean ready = service.getStore().isReady();
		String n = !in ? (t != null ? "You're not in a party. Your own progress still counts." : "")
			: !ready ? "Log in to roll for the group."
			: confirm ? "Not everyone is done yet. Click again to give the whole group a new task."
			: t == null && group.isOwner() ? "Everyone in the party gets the same task. Each of you has to complete it."
			: !group.isOwner() && ownerName != null ? BingoPanel.who(ownerName, "roll for the group")
			: "";
		note.setText(Ui.wrapped(n));
		note.setVisible(!n.isEmpty());
		roll.setVisible(in && group.isOwner());
		roll.setEnabled(ready && !service.getPool().isEmpty());
		roll.setText(confirm ? "Roll it anyway" : t == null ? "Roll for the group" : "Roll a new group task");
	}
}
