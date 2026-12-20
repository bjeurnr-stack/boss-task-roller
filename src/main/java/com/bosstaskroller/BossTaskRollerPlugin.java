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
import java.util.EnumSet;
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
import net.runelite.api.events.GameTick;
import net.runelite.client.Notifier;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.PartyChanged;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.ItemStack;
import net.runelite.client.party.PartyMember;
import net.runelite.client.party.PartyService;
import net.runelite.client.party.WSClient;
import net.runelite.client.party.events.UserPart;
import net.runelite.client.party.messages.PartyMemberMessage;
import net.runelite.client.party.messages.UserSync;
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
	private static final String OWNERS = "owners";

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

	@Inject
	private PartyService partyService;
	@Inject
	private WSClient wsClient;
	@Inject
	private ClientThread clientThread;

	private TaskService service;
	private GroupService group;
	/** When the last game tick was, for the clock of time goals. Client thread only. */
	private long lastTick;
	private BossTaskPanel panel;
	private NavigationButton navButton;

	/** Copy for the overlay, which draws on another thread. Null when there is nothing to show. */
	@Getter
	private volatile Progress progress;

	@Value
	static class Progress
	{
		String name;
		String status;
		boolean complete;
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
		service.setOnReached(text -> notifier.notify(config.notifyDone(), text));
		group = new GroupService(service, new RuneLiteParty());
		group.setOnNews(text -> notifier.notify(config.notifyGroup(), text));
		panel = new BossTaskPanel(service, group,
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
		wsClient.registerMessage(BossTaskRollerTask.class);
		wsClient.registerMessage(BossTaskRollerProgress.class);
		wsClient.registerMessage(BossTaskRollerBingo.class);
		wsClient.registerMessage(BossTaskRollerBingoProgress.class);
		wsClient.registerMessage(BossTaskRollerTeamBingo.class);
		wsClient.registerMessage(BossTaskRollerShare.class);
		wsClient.registerMessage(BossTaskRollerOwner.class);
		wsClient.registerMessage(BossTaskRollerAdjust.class);
	}

	@Override
	protected void shutDown()
	{
		wsClient.unregisterMessage(BossTaskRollerTask.class);
		wsClient.unregisterMessage(BossTaskRollerProgress.class);
		wsClient.unregisterMessage(BossTaskRollerBingo.class);
		wsClient.unregisterMessage(BossTaskRollerBingoProgress.class);
		wsClient.unregisterMessage(BossTaskRollerTeamBingo.class);
		wsClient.unregisterMessage(BossTaskRollerShare.class);
		wsClient.unregisterMessage(BossTaskRollerOwner.class);
		wsClient.unregisterMessage(BossTaskRollerAdjust.class);
		overlayManager.remove(overlay);
		clientToolbar.removeNavigation(navButton);
		panel.stop();
		service.save();
		progress = null;
		panel = null;
		group = null;
		service = null;
		navButton = null;
	}

	private void updateProgress()
	{
		// Nothing during a spin, so the overlay doesn't give the result away
		Task t = service == null || panel == null || panel.isRolling() ? null : service.getCurrent();
		progress = t == null ? null : new Progress(service.boss(t).getName(), t.status(), t.isComplete());
	}

	/** Runs a change to the tasks on the Swing thread and shows it, also to the party. */
	private void change(BooleanSupplier change)
	{
		SwingUtilities.invokeLater(() ->
		{
			if (panel == null)
			{
				return;
			}
			if (change.getAsBoolean())
			{
				panel.refreshTasks();
				group.sendChanges();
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
				group.onAccount();
				panel.refreshAll();
			}
		});
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (BossTaskRollerConfig.GROUP.equals(event.getGroup()) && !STATE.equals(event.getKey())
			&& !EXCLUDED.equals(event.getKey()) && !OWNERS.equals(event.getKey()))
		{
			SwingUtilities.invokeLater(() ->
			{
				if (panel != null)
				{
					panel.refreshAll();
				}
			});
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		long now = System.currentTimeMillis();
		// A long gap means the game was not running, such as after logging in again
		long passed = Math.min(now - lastTick, 2000);
		lastTick = now;
		if (passed > 0)
		{
			change(() -> service.onTime(passed));
		}
	}

	@Subscribe
	public void onBossTaskRollerTask(BossTaskRollerTask event)
	{
		onParty(() -> group.onTask(event));
	}

	@Subscribe
	public void onBossTaskRollerProgress(BossTaskRollerProgress event)
	{
		onParty(() -> group.onProgress(event));
	}

	@Subscribe
	public void onBossTaskRollerBingo(BossTaskRollerBingo event)
	{
		onParty(() -> group.onCard(event));
	}

	@Subscribe
	public void onBossTaskRollerBingoProgress(BossTaskRollerBingoProgress event)
	{
		onParty(() -> group.onRaceProgress(event));
	}

	@Subscribe
	public void onBossTaskRollerTeamBingo(BossTaskRollerTeamBingo event)
	{
		onParty(() -> group.onCard(event));
	}

	@Subscribe
	public void onBossTaskRollerShare(BossTaskRollerShare event)
	{
		onParty(() -> group.onShare(event));
	}

	@Subscribe
	public void onBossTaskRollerOwner(BossTaskRollerOwner event)
	{
		onParty(() -> group.onOwner(event));
	}

	@Subscribe
	public void onBossTaskRollerAdjust(BossTaskRollerAdjust event)
	{
		onParty(() -> group.onAdjust(event));
	}

	@Subscribe
	public void onUserSync(UserSync event)
	{
		onParty(() -> group.onJoin());
	}

	@Subscribe
	public void onUserPart(UserPart event)
	{
		onParty(() -> group.onLeave(event.getMemberId()));
	}

	@Subscribe
	public void onPartyChanged(PartyChanged event)
	{
		onParty(() -> group.onPartyChanged());
	}

	private void onParty(Runnable change)
	{
		SwingUtilities.invokeLater(() ->
		{
			if (panel != null)
			{
				change.run();
				panel.refreshTasks();
			}
		});
	}

	private class RuneLiteParty implements PartyLink
	{
		@Override
		public boolean isInParty()
		{
			return partyService.isInParty();
		}

		@Override
		public String getCode()
		{
			return partyService.getPartyPassphrase();
		}

		@Override
		public void create()
		{
			// Codes are made from item names, which have to be read on the client thread
			clientThread.invokeLater(() -> partyService.changeParty(partyService.generatePassphrase()));
		}

		@Override
		public void join(String code)
		{
			partyService.changeParty(code);
		}

		@Override
		public void leave()
		{
			partyService.changeParty(null);
		}

		@Override
		public void send(PartyMemberMessage message)
		{
			partyService.send(message);
		}

		@Override
		public boolean isMe(long memberId)
		{
			PartyMember me = partyService.getLocalMember();
			return me != null && me.getMemberId() == memberId;
		}

		@Override
		public String getMyName()
		{
			return name(partyService.getLocalMember());
		}

		@Override
		public String getName(long memberId)
		{
			String name = name(partyService.getMemberById(memberId));
			return name == null ? "Friend " + Math.abs(memberId % 1000) : name;
		}

		/** RuneLite gives members without a known name a placeholder such as "<unknown>". */
		private String name(PartyMember m)
		{
			String name = m == null ? null : m.getDisplayName();
			return name == null || name.isEmpty() || name.startsWith("<") ? null : name;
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
		public String loadOwners()
		{
			return configManager.getConfiguration(BossTaskRollerConfig.GROUP, OWNERS);
		}

		@Override
		public void saveOwners(String json)
		{
			configManager.setConfiguration(BossTaskRollerConfig.GROUP, OWNERS, json);
		}

		@Override
		public Set<GoalType> getGoals()
		{
			Set<GoalType> goals = EnumSet.noneOf(GoalType.class);
			if (config.goalKills())
			{
				goals.add(GoalType.KILLS);
			}
			if (config.goalUnique())
			{
				goals.add(GoalType.UNIQUE);
			}
			if (config.goalGp())
			{
				goals.add(GoalType.GP);
			}
			if (config.goalTime())
			{
				goals.add(GoalType.TIME);
			}
			return goals;
		}

		@Override
		public void setGoal(GoalType goal, boolean on)
		{
			String key = goal == GoalType.KILLS ? "goalKills" : goal == GoalType.UNIQUE ? "goalUnique"
				: goal == GoalType.GP ? "goalGp" : "goalTime";
			configManager.setConfiguration(BossTaskRollerConfig.GROUP, key, on);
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
