package com.bosstaskroller;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.util.Comparator;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.util.QuantityFormatter;

/** The items received on a task. */
class DropsView extends JPanel
{
	private static final int PER_ROW = 5;

	private final BiConsumer<JLabel, Drop> itemIcons;
	private String shown;

	DropsView(BiConsumer<JLabel, Drop> itemIcons)
	{
		super(new BorderLayout(0, 6));
		this.itemIcons = itemIcons;
		setOpaque(false);
	}

	static List<Drop> byValue(Task t)
	{
		return t.getDrops().stream().sorted(Comparator.comparingLong(Drop::getValue).reversed()).collect(Collectors.toList());
	}

	void show(Task t, Boss b)
	{
		// Called on every tick of a clock, so only rebuild for new drops
		String key = b.getId() + t.getRolledAt() + t.getDrops();
		if (key.equals(shown))
		{
			return;
		}
		shown = key;
		removeAll();
		JPanel top = new JPanel(new BorderLayout());
		top.setOpaque(false);
		top.add(Ui.heading("Drops on this task"), BorderLayout.WEST);
		add(top, BorderLayout.NORTH);

		if (t.getDrops().isEmpty())
		{
			add(Ui.text(Ui.wrapped(b.getGroup() == BossGroup.ROOM ? "Raid bosses have no loot of their own."
				: b.getLoot().isEmpty() ? "RuneLite doesn't track loot for this one."
				: "No drops yet.")), BorderLayout.CENTER);
			return;
		}
		JLabel value = Ui.text(QuantityFormatter.quantityToStackSize(t.getTotalValue()) + " gp");
		value.setForeground(Ui.YELLOW);
		value.setToolTipText(QuantityFormatter.formatNumber(t.getTotalValue()) + " gp");
		top.add(value, BorderLayout.EAST);

		JPanel grid = new JPanel(new GridLayout(0, PER_ROW, 1, 1));
		grid.setOpaque(false);
		List<Drop> sorted = byValue(t);
		sorted.forEach(d -> grid.add(slot(d, b)));
		for (int i = sorted.size(); i % PER_ROW != 0; i++)
		{
			grid.add(slot(null, b));
		}
		add(grid, BorderLayout.CENTER);
	}

	private JLabel slot(Drop d, Boss b)
	{
		JLabel l = new JLabel("", SwingConstants.CENTER);
		l.setOpaque(true);
		l.setBackground(d != null && b.isUnique(d.getName()) ? Ui.RED : ColorScheme.DARKER_GRAY_COLOR);
		l.setPreferredSize(new Dimension(40, 40));
		if (d != null)
		{
			l.setToolTipText("<html>" + d.getName() + " x " + QuantityFormatter.formatNumber(d.getQuantity())
				+ "<br>" + (d.getValue() > 0 ? QuantityFormatter.formatNumber(d.getValue()) + " gp" : "No GE price") + "</html>");
			itemIcons.accept(l, d);
		}
		return l;
	}
}
