package com.bosstaskroller;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.Image;
import java.awt.Insets;
import java.awt.image.BufferedImage;
import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.plaf.basic.BasicProgressBarUI;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.util.ImageUtil;

/** Looks shared by the panel's tabs. */
class Ui
{
	static final Color PAPER = new Color(0xDCC898);
	static final Color BROWN = new Color(0x33210F);
	static final Color RED = new Color(0x8D1410);
	static final Color BAR = new Color(0xB03A2E);
	static final Color YELLOW = new Color(0xFFE81A);
	static final Color DONE = new Color(0x2E7D32);

	private Ui()
	{
	}

	static BufferedImage image(Boss b)
	{
		return ImageUtil.loadImageResource(Ui.class, "bosses/" + b.getId() + ".png");
	}

	static ImageIcon icon(Boss b, int width)
	{
		return new ImageIcon(image(b).getScaledInstance(width, -1, Image.SCALE_SMOOTH));
	}

	static JPanel column(int gap)
	{
		JPanel p = new JPanel(new RowLayout(gap));
		p.setOpaque(false);
		return p;
	}

	static JButton button(String text, String tip)
	{
		JButton b = new JButton(text);
		b.setToolTipText(tip);
		b.setFocusPainted(false);
		b.setMargin(new Insets(2, 2, 2, 2));
		b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		return b;
	}

	static void style(JProgressBar bar)
	{
		// The default text colour is hard to read on the filled part
		bar.setUI(new BasicProgressBarUI()
		{
			@Override
			protected Color getSelectionForeground()
			{
				return Color.WHITE;
			}

			@Override
			protected Color getSelectionBackground()
			{
				return Color.WHITE;
			}
		});
		bar.setBorderPainted(false);
		bar.setStringPainted(true);
		bar.setFont(FontManager.getRunescapeSmallFont());
		bar.setPreferredSize(new Dimension(0, 20));
		bar.setBackground(ColorScheme.DARKER_GRAY_COLOR);
	}

	static JButton mainButton(String text)
	{
		JButton b = button(text, null);
		b.setFont(FontManager.getRunescapeBoldFont());
		b.setBackground(RED);
		b.setForeground(YELLOW);
		b.setPreferredSize(new Dimension(0, 40));
		return b;
	}

	static JLabel heading(String s)
	{
		JLabel l = new JLabel(s);
		l.setFont(FontManager.getRunescapeBoldFont());
		l.setForeground(PAPER);
		return l;
	}

	static JLabel text(String s)
	{
		JLabel l = new JLabel(s);
		l.setFont(FontManager.getRunescapeSmallFont());
		l.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		return l;
	}

	/** A name with a status behind it. */
	static JPanel row(String name, String status, boolean done)
	{
		JPanel row = new JPanel(new BorderLayout(6, 0));
		row.setBackground(done ? DONE : ColorScheme.DARKER_GRAY_COLOR);
		row.setBorder(BorderFactory.createEmptyBorder(5, 6, 5, 6));
		JLabel n = new JLabel();
		// Names come from other players: never let Swing read them as HTML
		n.putClientProperty("html.disable", true);
		n.setText(name);
		row.add(n, BorderLayout.CENTER);
		row.add(text(status), BorderLayout.EAST);
		return row;
	}

	/** Two buttons next to each other. */
	static JPanel pair(JButton a, JButton b)
	{
		JPanel p = new JPanel(new GridLayout(1, 2, 4, 0));
		p.setOpaque(false);
		p.add(a);
		p.add(b);
		return p;
	}

	// Swing needs a fixed width to wrap text; its px are about 1.3 screen pixels
	static String wrapped(String s)
	{
		return s.isEmpty() ? "" : "<html><body style='width:146px'>" + s;
	}

	static String centered(String s)
	{
		return "<html><body style='width:142px;text-align:center'>" + s;
	}

	/** For text from outside the plugin, such as player names. */
	static String escape(String s)
	{
		return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}
}
