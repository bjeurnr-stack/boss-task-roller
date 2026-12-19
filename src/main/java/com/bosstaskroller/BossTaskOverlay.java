package com.bosstaskroller;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import javax.inject.Inject;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.LineComponent;

class BossTaskOverlay extends OverlayPanel
{
	private final BossTaskRollerPlugin plugin;
	private final BossTaskRollerConfig config;

	@Inject
	BossTaskOverlay(BossTaskRollerPlugin plugin, BossTaskRollerConfig config)
	{
		super(plugin);
		this.plugin = plugin;
		this.config = config;
		setPosition(OverlayPosition.TOP_LEFT);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		BossTaskRollerPlugin.Progress p = plugin.getProgress();
		if (p == null || !config.showOverlay())
		{
			return null;
		}
		panelComponent.setPreferredSize(new Dimension(160, 0));
		panelComponent.getChildren().add(LineComponent.builder()
			.left(p.getName())
			.right(p.getDone() + "/" + p.getAmount())
			.rightColor(p.getDone() >= p.getAmount() ? Color.GREEN : Color.WHITE)
			.build());
		return super.render(graphics);
	}
}
