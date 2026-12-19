package com.bosstaskroller;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.text.DateFormat;
import java.util.Comparator;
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
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.SwingConstants;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.components.IconTextField;
import net.runelite.client.ui.components.materialtabs.MaterialTab;
import net.runelite.client.ui.components.materialtabs.MaterialTabGroup;
import net.runelite.client.util.ImageUtil;
import net.runelite.client.util.LinkBrowser;
import net.runelite.client.util.QuantityFormatter;

class BossTaskPanel extends PluginPanel
{
	private static final Color PAPER = new Color(0xDCC898);
	private static final Color BROWN = new Color(0x33210F);
	private static final Color RED = new Color(0x8D1410);
	private static final Color YELLOW = new Color(0xFFE81A);
	private static final int SPIN_FRAMES = 17;
	private static final int DROPS_PER_ROW = 5;

	private final TaskService service;
	private final BiConsumer<JLabel, Drop> itemIcons;
	private final Runnable onChange;
	private final Random random = new Random();

	private final JLabel picture = new JLabel("", SwingConstants.CENTER);
	private final JLabel title = new JLabel("", SwingConstants.CENTER);
	private final JLabel where = new JLabel("", SwingConstants.CENTER);
	private final JProgressBar bar = new JProgressBar();
	private final JPanel controls = new JPanel(new GridLayout(1, 3, 4, 0));
	private final JButton less = button("-1", "Remove a kill");
	private final JButton more = button("+1", "Add a kill");
	private final JButton finish = button("Finish", "Move this task to the log");
	private final JButton wiki = button("Wiki guide", "Open this boss on the wiki");
	private final JButton roll = button("Roll a task", null);
	private final JLabel note = text("");
	private final JPanel drops = new JPanel(new BorderLayout(0, 6));

	private final JLabel poolCount = text("");
	private final JComboBox<TaskSize> size = new JComboBox<>(TaskSize.values());
	private final Map<Boss, JCheckBox> checks = new LinkedHashMap<>();
	private final Map<Boss, JPanel> rows = new LinkedHashMap<>();
	private final Map<BossGroup, JCheckBox> groupChecks = new EnumMap<>(BossGroup.class);

	private final JPanel log = column(8);

	private final MaterialTabGroup tabs;
	private Timer spin;
	private boolean confirmDrop;

	BossTaskPanel(TaskService service, BiConsumer<JLabel, Drop> itemIcons, Runnable onChange)
	{
		this.service = service;
		this.itemIcons = itemIcons;
		this.onChange = onChange;

		setLayout(new BorderLayout(0, 8));
		setBackground(ColorScheme.DARK_GRAY_COLOR);

		JPanel display = new JPanel(new BorderLayout());
		display.setOpaque(false);
		tabs = new MaterialTabGroup(display);
		tabs.addTab(new MaterialTab("Task", tabs, buildTaskTab()));
		tabs.addTab(new MaterialTab("Bosses", tabs, buildBossTab()));
		tabs.addTab(new MaterialTab("Log", tabs, log));
		showTab(0);
		add(tabs, BorderLayout.NORTH);
		add(display, BorderLayout.CENTER);

		refreshAll();
	}

	void showTab(int index)
	{
		tabs.select(tabs.getTab(index));
	}

	// ---------- building

	private JPanel buildTaskTab()
	{
		JPanel card = column(4);
		card.setOpaque(true);
		card.setBackground(PAPER);
		card.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createLineBorder(new Color(0x5F5140), 2), BorderFactory.createEmptyBorder(8, 2, 8, 2)));
		picture.setPreferredSize(new Dimension(0, 150));
		title.setFont(FontManager.getRunescapeBoldFont());
		title.setForeground(RED);
		where.setFont(FontManager.getRunescapeSmallFont());
		where.setForeground(BROWN);
		card.add(picture);
		card.add(title);
		card.add(where);

		bar.setStringPainted(true);
		bar.setFont(FontManager.getRunescapeSmallFont());
		bar.setPreferredSize(new Dimension(0, 20));
		bar.setBackground(ColorScheme.DARKER_GRAY_COLOR);

		controls.setOpaque(false);
		controls.add(less);
		controls.add(more);
		controls.add(finish);
		less.addActionListener(e -> adjust(-1));
		more.addActionListener(e -> adjust(1));
		finish.addActionListener(e ->
		{
			confirmDrop = false;
			service.finish();
			refreshAll();
		});
		wiki.addActionListener(e -> LinkBrowser.browse("https://oldschool.runescape.wiki/?search="
			+ service.boss(service.getCurrent()).getName()
			.replaceAll(" \\(awakened\\)| spawns$| chests$|: (Challenge|Hard|Expert) Mode", "").replace(" ", "+")));

		roll.setFont(FontManager.getRunescapeBoldFont());
		roll.setBackground(RED);
		roll.setForeground(YELLOW);
		roll.setPreferredSize(new Dimension(0, 40));
		roll.addActionListener(e -> roll());

		drops.setOpaque(false);

		JPanel tab = column(6);
		tab.add(card);
		tab.add(bar);
		tab.add(controls);
		tab.add(roll);
		tab.add(note);
		tab.add(drops);
		tab.add(wiki);
		return tab;
	}

	private JPanel buildBossTab()
	{
		JPanel tab = column(6);
		JPanel sizeRow = new JPanel(new BorderLayout(8, 0));
		sizeRow.setOpaque(false);
		sizeRow.add(new JLabel("Task size"), BorderLayout.WEST);
		sizeRow.add(size, BorderLayout.CENTER);
		size.setToolTipText("Set the Custom range in the plugin's settings");
		size.addActionListener(e ->
		{
			if (size.getSelectedItem() != service.getStore().getSize())
			{
				service.getStore().setSize((TaskSize) size.getSelectedItem());
			}
		});
		tab.add(sizeRow);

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
		tab.add(search);
		tab.add(poolCount);

		Map<Boss, JLabel> icons = new LinkedHashMap<>();
		for (BossGroup g : BossGroup.values())
		{
			List<Boss> members = service.getBosses().stream().filter(b -> b.getGroup() == g).collect(Collectors.toList());
			JCheckBox all = new JCheckBox();
			all.setFont(FontManager.getRunescapeBoldFont());
			all.setForeground(PAPER);
			all.setOpaque(false);
			all.setToolTipText("Turn the whole group on or off");
			all.addActionListener(e -> include(members, all.isSelected()));
			groupChecks.put(g, all);
			tab.add(all);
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
				tab.add(row);
			}
		}
		loadIcons(icons);
		return tab;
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
					ImageIcon icon = smallIcon(b);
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

	private void adjust(int delta)
	{
		confirmDrop = false;
		service.adjust(delta);
		refreshTask();
	}

	private void include(List<Boss> list, boolean on)
	{
		service.setIncluded(list, on);
		refreshPool();
		refreshTask();
	}

	private void roll()
	{
		Task old = service.getCurrent();
		if (old != null && old.getDone() > 0 && !old.isComplete() && !confirmDrop)
		{
			confirmDrop = true;
			refreshTask();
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
			picture.setIcon(new ImageIcon(image(b)));
			title.setText(centered(b.getName()));
			spin.setDelay(50 + (int) (Math.pow(frame[0]++ / 16.0, 3) * 260));
		});
		refreshTask();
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
		refreshSize();
		refreshPool();
		refreshTask();
		refreshLog();
	}

	void refreshSize()
	{
		size.setSelectedItem(service.getStore().getSize());
	}

	private void refreshPool()
	{
		List<Boss> pool = service.getPool();
		poolCount.setText(pool.size() + " of " + checks.size() + " in the roll");
		checks.forEach((b, c) -> c.setSelected(service.isIncluded(b)));
		groupChecks.forEach((g, c) ->
		{
			long all = checks.keySet().stream().filter(b -> b.getGroup() == g).count();
			long on = pool.stream().filter(b -> b.getGroup() == g).count();
			c.setSelected(on > 0);
			c.setText(g.getTitle() + " " + on + "/" + all);
		});
	}

	void refreshTask()
	{
		onChange.run();
		boolean rolling = isRolling();
		boolean ready = service.getStore().isReady();
		boolean empty = service.getPool().isEmpty();
		Task t = service.getCurrent();
		boolean show = t != null && !rolling;

		for (JComponent c : new JComponent[]{bar, controls, wiki, drops})
		{
			c.setVisible(show);
		}
		roll.setEnabled(ready && !empty && !rolling);
		roll.setText(rolling ? "Rolling..." : confirmDrop ? "Drop it and roll"
			: t == null ? "Roll a task" : t.isComplete() ? "Finish and roll next" : "Roll another task");
		String n = !ready ? "Log in to roll. Each account has its own task."
			: empty ? "Every boss is switched off. Turn some on in the Bosses tab."
			: confirmDrop ? "You have progress on this task. Click again to drop it."
			: show && t.isComplete() ? "Task done!"
			: show && !service.boss(t).isTracked() ? "This one can't be counted automatically. Use +1 after each kill." : "";
		note.setText(wrapped(n));
		note.setVisible(!n.isEmpty());

		if (rolling)
		{
			where.setText(" ");
		}
		else if (t == null)
		{
			picture.setIcon(new ImageIcon(image(service.getBosses().stream()
				.filter(b -> b.getId().equals("duke-sucellus")).findFirst().orElse(service.getBosses().get(0)))));
			title.setText(centered("What are you killing today?"));
			where.setText(" ");
		}
		else
		{
			Boss b = service.boss(t);
			picture.setIcon(new ImageIcon(image(b)));
			title.setText(centered(b.describe(t.getAmount())));
			where.setText(b.getWhere());
			bar.setMaximum(t.getAmount());
			bar.setValue(t.getDone());
			bar.setString(t.getDone() + " / " + t.getAmount());
			bar.setForeground(t.isComplete() ? ColorScheme.PROGRESS_COMPLETE_COLOR : new Color(0xB03A2E));
			less.setEnabled(t.getDone() > 0);
			more.setEnabled(!t.isComplete());
			showDrops(t, b);
		}
		revalidate();
		repaint();
	}

	private void showDrops(Task t, Boss b)
	{
		drops.removeAll();
		JLabel head = new JLabel("Drops on this task");
		head.setFont(FontManager.getRunescapeBoldFont());
		head.setForeground(PAPER);
		JPanel top = new JPanel(new BorderLayout());
		top.setOpaque(false);
		top.add(head, BorderLayout.WEST);
		drops.add(top, BorderLayout.NORTH);

		if (t.getDrops().isEmpty())
		{
			drops.add(text(wrapped(b.getGroup() == BossGroup.ROOM
				? "Raid bosses have no loot of their own."
				: b.getLoot().isEmpty() ? "RuneLite doesn't track loot for this one."
				: "No drops yet.")), BorderLayout.CENTER);
			return;
		}
		JLabel value = text(gp(t.getTotalValue()) + " gp");
		value.setForeground(YELLOW);
		value.setToolTipText(QuantityFormatter.formatNumber(t.getTotalValue()) + " gp");
		top.add(value, BorderLayout.EAST);

		JPanel grid = new JPanel(new GridLayout(0, DROPS_PER_ROW, 1, 1));
		grid.setOpaque(false);
		List<Drop> sorted = byValue(t);
		sorted.forEach(d -> grid.add(slot(d)));
		for (int i = sorted.size(); i % DROPS_PER_ROW != 0; i++)
		{
			grid.add(slot(null));
		}
		drops.add(grid, BorderLayout.CENTER);
	}

	private JLabel slot(Drop d)
	{
		JLabel l = new JLabel("", SwingConstants.CENTER);
		l.setOpaque(true);
		l.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		l.setPreferredSize(new Dimension(40, 40));
		if (d != null)
		{
			l.setToolTipText("<html>" + d.getName() + " x " + QuantityFormatter.formatNumber(d.getQuantity())
				+ "<br>" + (d.getValue() > 0 ? QuantityFormatter.formatNumber(d.getValue()) + " gp" : "No GE price") + "</html>");
			itemIcons.accept(l, d);
		}
		return l;
	}

	private void refreshLog()
	{
		log.removeAll();
		List<Task> done = service.getFinished();
		if (done.isEmpty())
		{
			log.add(text(wrapped("Finished tasks and their drops are listed here.")));
		}
		else if (service.getCurrent() == null)
		{
			JButton undo = button("Undo last finish", "Make the newest one your current task again");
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
			row.add(new JLabel(smallIcon(b)), BorderLayout.WEST);

			JPanel lines = column(2);
			JLabel name = new JLabel("<html><body style='width:108px'>" + b.describe(t.getAmount()));
			name.setFont(FontManager.getRunescapeFont());
			name.setForeground(Color.WHITE);
			lines.add(name);
			lines.add(text(t.getDone() + "/" + t.getAmount() + ", " + date.format(new Date(t.getFinishedAt()))));
			row.add(lines, BorderLayout.CENTER);

			if (!t.getDrops().isEmpty())
			{
				String list = byValue(t).stream()
					.map(d -> (d.getQuantity() > 1 ? gp(d.getQuantity()) + " " : "") + d.getName())
					.collect(Collectors.joining(", "));
				row.add(text(wrapped("<font color='#FFE81A'>" + gp(t.getTotalValue()) + " gp</font>: " + list)), BorderLayout.SOUTH);
			}
			log.add(row);
		}
		log.revalidate();
		log.repaint();
	}

	// ---------- helpers

	private static List<Drop> byValue(Task t)
	{
		return t.getDrops().stream().sorted(Comparator.comparingLong(Drop::getValue).reversed()).collect(Collectors.toList());
	}

	private static BufferedImage image(Boss b)
	{
		return ImageUtil.loadImageResource(BossTaskPanel.class, "bosses/" + b.getId() + ".png");
	}

	private static ImageIcon smallIcon(Boss b)
	{
		return new ImageIcon(image(b).getScaledInstance(36, -1, Image.SCALE_SMOOTH));
	}

	private static JPanel column(int gap)
	{
		JPanel p = new JPanel(new RowLayout(gap));
		p.setOpaque(false);
		return p;
	}

	private static JButton button(String text, String tip)
	{
		JButton b = new JButton(text);
		b.setToolTipText(tip);
		b.setFocusPainted(false);
		b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		return b;
	}

	private static JLabel text(String s)
	{
		JLabel l = new JLabel(s);
		l.setFont(FontManager.getRunescapeSmallFont());
		l.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		return l;
	}

	// Swing needs a fixed width to wrap text; its px are about 1.3 screen pixels
	private static String wrapped(String s)
	{
		return s.isEmpty() ? "" : "<html><body style='width:146px'>" + s;
	}

	private static String centered(String s)
	{
		return "<html><body style='width:142px;text-align:center'>" + s;
	}

	private static String gp(long v)
	{
		return QuantityFormatter.quantityToStackSize(v);
	}
}
