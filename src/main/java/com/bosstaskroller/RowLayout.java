package com.bosstaskroller;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.LayoutManager;
import lombok.RequiredArgsConstructor;

/** Stacks components from the top at full width. Hidden ones take no space and leave no gap. */
@RequiredArgsConstructor
class RowLayout implements LayoutManager
{
	private final int gap;

	@Override
	public Dimension preferredLayoutSize(Container parent)
	{
		Insets in = parent.getInsets();
		int width = 0;
		int height = 0;
		for (Component c : parent.getComponents())
		{
			if (c.isVisible())
			{
				Dimension d = c.getPreferredSize();
				width = Math.max(width, d.width);
				height += d.height + (height > 0 ? gap : 0);
			}
		}
		return new Dimension(width + in.left + in.right, height + in.top + in.bottom);
	}

	@Override
	public Dimension minimumLayoutSize(Container parent)
	{
		return preferredLayoutSize(parent);
	}

	@Override
	public void layoutContainer(Container parent)
	{
		Insets in = parent.getInsets();
		int y = in.top;
		for (Component c : parent.getComponents())
		{
			if (c.isVisible())
			{
				int h = c.getPreferredSize().height;
				c.setBounds(in.left, y, parent.getWidth() - in.left - in.right, h);
				y += h + gap;
			}
		}
	}

	@Override
	public void addLayoutComponent(String name, Component c)
	{
	}

	@Override
	public void removeLayoutComponent(Component c)
	{
	}
}
