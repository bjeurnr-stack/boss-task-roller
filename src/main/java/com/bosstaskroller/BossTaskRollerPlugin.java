package com.bosstaskroller;

import com.google.common.reflect.TypeToken;
import com.google.gson.Gson;
import com.google.inject.Provides;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BooleanSupplier;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.Getter;
import lombok.Value;
import net.runelite.api.ChatMessageType;
import net.runelite.api.events.ChatMessage;
import net.runelite.client.Notifier;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.ItemStack;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.loottracker.LootReceived;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.ImageUtil;
import net.runelite.http.api.loottracker.LootRecordType;

@PluginDescriptor(
	name = "Boss Task Roller",
	description = "Rolls a random boss task, counts your kills and shows the drops you got on it",
	tags = {"boss", "task", "random", "roll", "loot", "drops", "pvm"}
)
public class BossTaskRollerPlugin extends Plugin
{
	private static final String STATE = "state";
	private static final String EXCLUDED = "excluded";

	@Inject
	private ClientToolbar clientToolbar;
	@Inject
	private ConfigManager configManager;
	@Inject
	private BossTaskRollerConfig config;
	@Inject
	private ItemManager itemManager;
	@Inject
	private OverlayManager overlayManager;
	@Inject
	private BossTaskOverlay overlay;
	@Inject
	private Notifier notifier;
	@Inject
	private Gson gson;

	private TaskService service;
	private BossTaskPanel panel;
	private NavigationButton navButton;

	/** Copy for the overlay, which draws on another thread. Null when there is nothing to show. */
	@Getter
	private volatile Progress progress;

	@Value
	static class Progress
	{
		String name;
		int done;
		int amount;
	}

	@Provides
	BossTaskRollerConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(BossTaskRollerConfig.class);
	}

	static List<Boss> loadBosses(Gson gson) throws IOException
	{
		try (InputStream in = BossTaskRollerPlugin.class.getResourceAsStream("bosses.json"))
		{
			return gson.fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), new TypeToken<List<Boss>>()
			{
			}.getType());
		}
	}

	@Override
	protected void startUp() throws Exception
	{
		service = new TaskService(loadBosses(gson), gson, new ConfigStore(), new Random());
		panel = new BossTaskPanel(service,
			(label, drop) -> itemManager.getImage(drop.getId(), (int) Math.min(Integer.MAX_VALUE, drop.getQuantity()),
				drop.getQuantity() > 1).addTo(label),
			this::updateProgress);
		updateProgress();
		navButton = NavigationButton.builder()
			.tooltip("Boss Task Roller")
			.icon(ImageUtil.loadImageResource(getClass(), "icon.png"))
			.priority(7)
			.panel(panel)
			.build();
		clientToolbar.addNavigation(navButton);
		overlayManager.add(overlay);
	}

	@Override
	protected void shutDown()
	{
		overlayManager.remove(overlay);
		clientToolbar.removeNavigation(navButton);
		panel.stop();
		progress = null;
		panel = null;
		service = null;
		navButton = null;
	}

	private void updateProgress()
	{
		// Nothing during a spin, so the overlay doesn't give the result away
		Task t = service == null || panel == null || panel.isRolling() ? null : service.getCurrent();
		progress = t == null ? null : new Progress(service.boss(t).getName(), t.getDone(), t.getAmount());
	}

	/** Runs a change on the Swing thread and tells the player if it completed the task. */
	private void change(BooleanSupplier change)
	{
		SwingUtilities.invokeLater(() ->
		{
			if (panel == null)
			{
				return;
			}
			Task t = service.getCurrent();
			boolean was = t != null && t.isComplete();
			if (change.getAsBoolean())
			{
				panel.refreshTask();
				if (!was && t != null && t.isComplete())
				{
					notifier.notify(config.notifyDone(), "Boss task done: " + service.boss(t).describe(t.getAmount()));
				}
			}
		});
	}

	@Subscribe
	public void onLootReceived(LootReceived event)
	{
		// Other types are players, pickpockets, and messages that are not kills
		if (event.getType() != LootRecordType.NPC && event.getType() != LootRecordType.EVENT)
		{
			return;
		}
		String source = (event.getType() == LootRecordType.EVENT ? "event/" : "") + event.getName();
		int level = event.getCombatLevel();
		int kills = event.getAmount();
		// Names and prices have to be looked up here, on the client thread
		List<Drop> drops = new ArrayList<>();
		for (ItemStack stack : event.getItems())
		{
			int id = itemManager.canonicalize(stack.getId());
			drops.add(new Drop(id, itemManager.getItemComposition(id).getName(), stack.getQuantity(),
				(long) itemManager.getItemPrice(id) * stack.getQuantity()));
		}
		change(() -> service.onLoot(source, level, kills, drops));
	}

	@Subscribe
	public void onChatMessage(ChatMessage event)
	{
		ChatMessageType type = event.getType();
		if (type != ChatMessageType.GAMEMESSAGE && type != ChatMessageType.SPAM
			&& type != ChatMessageType.FRIENDSCHATNOTIFICATION)
		{
			return;
		}
		KillCountMessage m = KillCountMessage.parse(event.getMessage());
		if (m != null)
		{
			change(() -> service.onKillCount(m));
		}
	}

	@Subscribe
	public void onRuneScapeProfileChanged(RuneScapeProfileChanged event)
	{
		SwingUtilities.invokeLater(() ->
		{
			if (panel != null)
			{
				panel.stop();
				service.reload();
				panel.refreshAll();
			}
		});
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (BossTaskRollerConfig.GROUP.equals(event.getGroup()) && BossTaskRollerConfig.TASK_SIZE.equals(event.getKey()))
		{
			SwingUtilities.invokeLater(() ->
			{
				if (panel != null)
				{
					panel.refreshSize();
				}
			});
		}
	}

	private class ConfigStore implements TaskStore
	{
		/** The account the loaded state belongs to, so a late save never lands on another account. */
		private String profile;

		@Override
		public boolean isReady()
		{
			return configManager.getRSProfileKey() != null;
		}

		@Override
		public String loadState()
		{
			profile = configManager.getRSProfileKey();
			return configManager.getConfiguration(BossTaskRollerConfig.GROUP, profile, STATE);
		}

		@Override
		public void saveState(String json)
		{
			if (profile != null)
			{
				configManager.setConfiguration(BossTaskRollerConfig.GROUP, profile, STATE, json);
			}
		}

		@Override
		public Set<String> loadExcluded()
		{
			String s = configManager.getConfiguration(BossTaskRollerConfig.GROUP, EXCLUDED);
			return s == null ? null : new HashSet<>(Arrays.asList(s.split(",")));
		}

		@Override
		public void saveExcluded(Set<String> ids)
		{
			configManager.setConfiguration(BossTaskRollerConfig.GROUP, EXCLUDED, String.join(",", new TreeSet<>(ids)));
		}

		@Override
		public TaskSize getSize()
		{
			return config.taskSize();
		}

		@Override
		public void setSize(TaskSize size)
		{
			configManager.setConfiguration(BossTaskRollerConfig.GROUP, BossTaskRollerConfig.TASK_SIZE, size);
		}

		@Override
		public int getCustomMin()
		{
			return config.customMin();
		}

		@Override
		public int getCustomMax()
		{
			return config.customMax();
		}
	}
}
