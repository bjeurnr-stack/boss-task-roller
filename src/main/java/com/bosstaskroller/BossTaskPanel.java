package com.bosstaskroller;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;
import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.components.IconTextField;
import net.runelite.client.util.QuantityFormatter;

class BossTaskPanel extends PluginPanel
{
	private static final int SPIN_FRAMES = 17;

	private final TaskService service;
	private final Runnable onChange;
	private final Random random = new Random();

	private final List<JButton> tabButtons = new ArrayList<>();
	private final List<JPanel> tabs = new ArrayList<>();
	private int tab;

	private final TaskView view;
	private final JButton roll = Ui.mainButton("");
	private final JLabel note = Ui.text("");
	private final BingoPanel bingo;
	private final GroupPanel group;
	private final GroupService groupService;

	private final JLabel poolCount = Ui.text("");
	private final JComboBox<TaskSize> size = new JComboBox<>(TaskSize.values());
	private final Map<GoalType, JCheckBox> goalChecks = new EnumMap<>(GoalType.class);
	private final Map<Boss, JCheckBox> checks = new LinkedHashMap<>();
	private final Map<Boss, JPanel> rows = new LinkedHashMap<>();
	private final Map<BossGroup, JCheckBox> groupChecks = new EnumMap<>(BossGroup.class);

	private final JPanel log = Ui.column(8);

	private Timer spin;
	private boolean confirmDrop;

	BossTaskPanel(TaskService service, GroupService groupService, BiConsumer<JLabel, Drop> itemIcons, Runnable onChange)
	{
		this.service = service;
		this.groupService = groupService;
		this.onChange = onChange;
		setLayout(new RowLayout(8));
		setBackground(ColorScheme.DARK_GRAY_COLOR);

		view = new TaskView(service, itemIcons, () ->
		{
			confirmDrop = false;
			refreshTasks();
		}, () ->
		{
			confirmDrop = false;
			service.finish();
			refreshAll();
		});
		bingo = new BingoPanel(service, groupService, itemIcons, this::refreshTasks);
		group = new GroupPanel(service, groupService, itemIcons, this::refreshAll);

		JPanel task = Ui.column(6);
		roll.addActionListener(e -> roll());
		task.add(view.getTop());
		task.add(roll);
		task.add(note);
		task.add(view.getBottom());

		JPanel bar = new JPanel(new GridLayout(1, 0, 1, 0));
		bar.setOpaque(false);
		add(bar);
		addTab(bar, "Task", task);
		addTab(bar, "Bingo", bingo);
		addTab(bar, "Group", group);
		addTab(bar, "Setup", buildSetup());
		addTab(bar, "Log", log);
		showTab(0);
		refreshAll();
	}

	private void addTab(JPanel bar, String name, JPanel content)
	{
		int index = tabs.size();
		JButton b = Ui.button(name, null);
		b.setFont(FontManager.getRunescapeSmallFont());
		b.setPreferredSize(new Dimension(0, 26));
		b.addActionListener(e -> showTab(index));
		tabButtons.add(b);
		tabs.add(content);
		bar.add(b);
		add(content);
	}

	void showTab(int index)
	{
		tab = index;
		for (int i = 0; i < tabs.size(); i++)
		{
			tabs.get(i).setVisible(i == index);
		}
		paintTabs();
		revalidate();
		repaint();
	}

	private void paintTabs()
	{
		if (tabs.get(tab) == group)
		{
			groupService.setNewTask(false);
		}
		else if (tabs.get(tab) == bingo)
		{
			groupService.setNewRace(false);
		}
		for (int i = 0; i < tabs.size(); i++)
		{
			boolean wants = tabs.get(i) == group && groupService.isNewTask() || tabs.get(i) == bingo && groupService.isNewRace();
			tabButtons.get(i).setBackground(i == tab ? Ui.PAPER : ColorScheme.DARKER_GRAY_COLOR);
			tabButtons.get(i).setForeground(i == tab ? Ui.BROWN : wants ? Ui.YELLOW : ColorScheme.LIGHT_GRAY_COLOR);
		}
	}

	private JPanel buildSetup()
	{
		JPanel setup = Ui.column(6);
		setup.add(Ui.heading("Kinds of goals"));
		JPanel goals = new JPanel(new GridLayout(2, 2));
		goals.setOpaque(false);
		for (GoalType g : GoalType.values())
		{
			JCheckBox c = new JCheckBox(g.getTitle());
			c.setFont(FontManager.getRunescapeSmallFont());
			c.setOpaque(false);
			c.setToolTipText(g.getHelp());
			c.addActionListener(e ->
			{
				service.getStore().setGoal(g, c.isSelected());
				refreshAll();
			});
			goalChecks.put(g, c);
			goals.add(c);
		}
		setup.add(goals);

		JPanel sizeRow = new JPanel(new BorderLayout(8, 0));
		sizeRow.setOpaque(false);
		sizeRow.add(Ui.heading("Task size"), BorderLayout.WEST);
		sizeRow.add(size, BorderLayout.CENTER);
		size.setToolTipText("Set the Custom range in the plugin's settings");
		size.addActionListener(e ->
		{
			if (size.getSelectedItem() != service.getStore().getSize())
			{
				service.getStore().setSize((TaskSize) size.getSelectedItem());
			}
		});
		setup.add(sizeRow);

		IconTextField search = new IconTextField();
		search.setIcon(IconTextField.Icon.SEARCH);
		search.setPreferredSize(new Dimension(0, 30));
		search.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		search.setHoverBackgroundColor(ColorScheme.DARK_GRAY_HOVER_COLOR);
		search.getDocument().addDocumentListener(new DocumentListener()
		{
			@Override
			public void insertUpdate(DocumentEvent e)
			{
				filter(search.getText());
			}

			@Override
			public void removeUpdate(DocumentEvent e)
			{
				filter(search.getText());
			}

			@Override
			public void changedUpdate(DocumentEvent e)
			{
				filter(search.getText());
			}
		});
		setup.add(search);
		setup.add(poolCount);

		Map<Boss, JLabel> icons = new LinkedHashMap<>();
		for (BossGroup g : BossGroup.values())
		{
			List<Boss> members = service.getBosses().stream().filter(b -> b.getGroup() == g).collect(Collectors.toList());
			JCheckBox all = new JCheckBox();
			all.setFont(FontManager.getRunescapeBoldFont());
			all.setForeground(Ui.PAPER);
			all.setOpaque(false);
			all.setToolTipText("Turn the whole group on or off");
			all.addActionListener(e -> include(members, all.isSelected()));
			groupChecks.put(g, all);
			setup.add(all);
			for (Boss b : members)
			{
				JCheckBox check = new JCheckBox(b.getName());
				check.setFont(FontManager.getRunescapeSmallFont());
				check.setOpaque(false);
				check.setToolTipText(b.getName() + ", " + b.getWhere());
				check.addActionListener(e -> include(List.of(b), check.isSelected()));
				checks.put(b, check);

				JLabel icon = new JLabel("", SwingConstants.CENTER);
				icon.setPreferredSize(new Dimension(36, 30));
				icons.put(b, icon);

				JPanel row = new JPanel(new BorderLayout(4, 0));
				row.setBackground(ColorScheme.DARKER_GRAY_COLOR);
				row.setBorder(BorderFactory.createEmptyBorder(2, 4, 2, 2));
				row.add(icon, BorderLayout.WEST);
				row.add(check, BorderLayout.CENTER);
				rows.put(b, row);
				setup.add(row);
			}
		}
		loadIcons(icons);
		return setup;
	}

	/** Reads the small pictures in the background, so opening RuneLite doesn't wait for them. */
	private void loadIcons(Map<Boss, JLabel> icons)
	{
		new SwingWorker<Void, Runnable>()
		{
			@Override
			protected Void doInBackground()
			{
				icons.forEach((b, label) ->
				{
					ImageIcon icon = Ui.icon(b, 36);
					publish(() -> label.setIcon(icon));
				});
				return null;
			}

			@Override
			protected void process(List<Runnable> ready)
			{
				ready.forEach(Runnable::run);
			}
		}.execute();
	}

	// ---------- actions

	boolean isRolling()
	{
		return spin != null;
	}

	/** Ends a spin early. The rolled task is already saved. */
	void stop()
	{
		if (spin != null)
		{
			spin.stop();
			spin = null;
		}
	}

	private void include(List<Boss> list, boolean on)
	{
		service.setIncluded(list, on);
		refreshAll();
	}

	private void roll()
	{
		Task old = service.getCurrent();
		if (old != null && old.isStarted() && !old.isComplete() && !confirmDrop)
		{
			confirmDrop = true;
			refreshTasks();
			return;
		}
		confirmDrop = false;
		if (old != null && old.isComplete())
		{
			service.finish();
		}
		List<Boss> pool = service.getPool();
		if (service.roll() == null)
		{
			refreshAll();
			return;
		}
		// The task is already saved: the spin is only for show
		int[] frame = {0};
		spin = new Timer(50, null);
		spin.addActionListener(e ->
		{
			if (frame[0] == SPIN_FRAMES)
			{
				stop();
				refreshAll();
				return;
			}
			Boss b = pool.get(random.nextInt(pool.size()));
			view.showBoss(b, b.getName());
			spin.setDelay(50 + (int) (Math.pow(frame[0]++ / 16.0, 3) * 260));
		});
		refreshTasks();
		spin.start();
	}

	private void filter(String text)
	{
		String q = text.trim().toLowerCase();
		rows.forEach((b, row) -> row.setVisible((b.getName() + " " + b.getWhere()).toLowerCase().contains(q)));
		groupChecks.forEach((g, c) -> c.setVisible(
			rows.entrySet().stream().anyMatch(e -> e.getKey().getGroup() == g && e.getValue().isVisible())));
		revalidate();
	}

	// ---------- showing

	void refreshAll()
	{
		refreshSetup();
		refreshTasks();
		refreshLog();
	}

	void refreshSetup()
	{
		size.setSelectedItem(service.getStore().getSize());
		goalChecks.forEach((g, c) -> c.setSelected(service.getStore().getGoals().contains(g)));
		poolCount.setText(service.getPool().size() + " of " + checks.size() + " in the roll");
		checks.forEach((b, c) -> c.setSelected(service.isIncluded(b)));
		groupChecks.forEach((g, c) ->
		{
			long all = checks.keySet().stream().filter(b -> b.getGroup() == g).count();
			long on = checks.keySet().stream().filter(b -> b.getGroup() == g && service.isIncluded(b)).count();
			c.setSelected(on > 0);
			c.setText(g.getTitle() + " " + on + "/" + all);
		});
	}

	/** Updates everything that changes while playing. */
	void refreshTasks()
	{
		onChange.run();
		refreshTask();
		bingo.refresh();
		group.refresh();
		paintTabs();
		revalidate();
		repaint();
	}

	private void refreshTask()
	{
		boolean rolling = isRolling();
		boolean ready = service.getStore().isReady();
		boolean empty = service.getPool().isEmpty();
		Task t = rolling ? null : service.getCurrent();

		roll.setEnabled(ready && !empty && !rolling);
		roll.setText(rolling ? "Rolling..." : confirmDrop ? "Drop it and roll"
			: t == null ? "Roll a task" : t.isComplete() ? "Finish and roll next" : "Roll another task");
		String n = !ready ? "Log in to roll. Each account has its own task."
			: empty ? "Nothing to roll. Turn on some bosses and goals in the Setup tab."
			: confirmDrop ? "You have progress on this task. Click again to drop it."
			: t == null ? ""
			: t.getGoal() == GoalType.TIME ? timeNote(t)
			: t.isComplete() ? "Task done!"
			: !service.boss(t).isTracked() ? "This one can't be counted automatically. Use +1 after each kill." : "";
		note.setText(Ui.wrapped(n));
		note.setVisible(!n.isEmpty());

		if (t != null)
		{
			view.showTask(t);
		}
		else if (!rolling)
		{
			view.showBoss(service.findBoss("duke-sucellus"), "What are you killing today?");
		}
	}

	private String timeNote(Task t)
	{
		int best = service.getBest(t);
		String record = best == 0 ? "" : " Your best is " + best + ".";
		return t.isComplete() ? (best > 0 && t.getKills() > best ? "New record! Your old best was " + best + "." : "Time's up!" + record)
			: t.isRunning() ? "The clock only runs while you're logged in." + record
			: "Press Start when you're ready. Kills count while the clock runs." + record;
	}

	private void refreshLog()
	{
		log.removeAll();
		List<Task> done = service.getFinished();
		if (done.isEmpty())
		{
			log.add(Ui.text(Ui.wrapped("Finished tasks and their drops are listed here.")));
		}
		else if (service.canUndoFinish())
		{
			JButton undo = Ui.button("Undo last finish", "Make the newest one your current task again");
			undo.addActionListener(e ->
			{
				service.undoFinish();
				refreshAll();
			});
			log.add(undo);
		}
		DateFormat date = DateFormat.getDateInstance(DateFormat.MEDIUM);
		for (Task t : done)
		{
			Boss b = service.boss(t);
			JPanel row = new JPanel(new BorderLayout(6, 4));
			row.setBackground(ColorScheme.DARKER_GRAY_COLOR);
			row.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
			row.add(new JLabel(Ui.icon(b, 36)), BorderLayout.WEST);

			JPanel lines = Ui.column(2);
			JLabel name = new JLabel("<html><body style='width:108px'>" + service.describe(t));
			name.setFont(FontManager.getRunescapeFont());
			name.setForeground(Color.WHITE);
			lines.add(name);
			lines.add(Ui.text("<html><body style='width:108px'>" + t.status() + "<br>"
				+ date.format(new Date(t.getFinishedAt())) + (t.isGroup() ? ", group" : "")));
			row.add(lines, BorderLayout.CENTER);

			if (!t.getDrops().isEmpty())
			{
				String list = DropsView.byValue(t).stream()
					.map(d -> (d.getQuantity() > 1 ? QuantityFormatter.quantityToStackSize(d.getQuantity()) + " " : "") + d.getName())
					.collect(Collectors.joining(", "));
				row.add(Ui.text(Ui.wrapped("<font color='#FFE81A'>" + QuantityFormatter.quantityToStackSize(t.getTotalValue())
					+ " gp</font>: " + list)), BorderLayout.SOUTH);
			}
			log.add(row);
		}
	}
}
