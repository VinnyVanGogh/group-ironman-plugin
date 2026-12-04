package com.vinnyvangogh.groupironman;

import com.google.inject.Provides;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.MenuAction;
import net.runelite.api.Point;
import net.runelite.api.events.CommandExecuted;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.chat.ChatColorType;
import net.runelite.client.chat.ChatMessageBuilder;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.OverlayMenuClicked;
import net.runelite.client.events.PartyChanged;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.party.PartyDataService;
import net.runelite.client.party.PartyDataType;
import net.runelite.client.party.WSClient;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.overlay.OverlayMenuEntry;
import net.runelite.client.ui.JagexColors;
import net.runelite.client.util.ColorUtil;
import net.runelite.client.util.ImageUtil;

/**
 * GIM Utilities.
 *
 * <p>Opt-in group sharing over RuneLite Party: member banks, the group storage
 * log, live stats with boosts and where each member is, inventories and
 * equipment, rune pouch, quiver and seed vault, drops and collection log
 * slots, "who has it?" and {@code ::find}, storage minimums and world map
 * markers. The features live in {@link GroupService}, which this plugin
 * registers on the event bus; this class owns the side panel and its button.
 *
 * <p>Party traffic goes only through RuneLite's own {@code PartyService}. The
 * plugin makes no network call of its own and runs no server: Discord posts are
 * the separate Discord Runner plugin's, handed over through RuneLite's
 * {@code PluginMessage} ({@link DiscordRunner}). It joins the
 * group's party by itself once there is a group key, so the Party plugin can
 * stay off. The key travels outside the game: "Copy group key" puts it on the
 * computer's clipboard for the player to send (e.g. in Discord) and "Paste
 * group key" saves one; the plugin never types into the game chatbox.
 */
@Slf4j
@PluginDescriptor(
	name = GroupIronmanPlugin.NAME,
	// The Plugin Hub name; getPluginDirectory() keeps the cache in .runelite/plugin-data/gim-utilities.
	internalName = "gim-utilities",
	// RuneLite moves the pre-Filepath cache folder (.runelite/gim-utilities) there on first use.
	legacyDataDirectory = GroupService.CACHE_DIR,
	description = "Share banks, group storage changes, stats and drops with your Group Ironman team over RuneLite Party",
	tags = {"group", "ironman", "gim", "party", "bank", "storage", "shared"}
)
public class GroupIronmanPlugin extends Plugin
{
	/** Shown in the plugin list and at the start of every chat line and notification this plugin writes. */
	static final String NAME = "GIM Utilities";

	@Inject
	private ClientToolbar clientToolbar;

	@Inject
	private OverlayManager overlayManager;

	private SyncReminder syncReminder;
	/** The sync-off chat line goes out once per login, the banner stays until synced. */
	private boolean syncRemindedThisLogin;

	/** The scene and minimap overlays for group members, and the Compare colours they read (refreshed each redraw). */
	private final List<MemberPlayerOverlay> memberOverlays = new ArrayList<>();
	private volatile Map<String, Color> memberColours = Collections.emptyMap();

	@Inject
	private WSClient wsClient;

	@Inject
	private EventBus eventBus;

	@Inject
	private GroupIronmanConfig config;

	@Inject
	private GroupService group;

	@Inject
	private GroupEventEngine events;

	@Inject
	private MemberMapMarkers markers;

	@Inject
	private PartyDataService partyDataService;

	@Inject
	private ItemManager itemManager;

	@Inject
	private SkillIconManager skillIconManager;

	@Inject
	private ClientThread clientThread;

	@Inject
	private SpriteManager spriteManager;

	/** RuneLite's shared background executor: the Banks and Storage tabs build their models here, not on Swing's thread. */
	@Inject
	private ScheduledExecutorService executor;

	@Inject
	private Client client;

	@Inject
	private ConfigManager configManager;

	@Inject
	private ChatMessageManager chatMessageManager;

	private GroupIronmanPanel panel;
	private NavigationButton navButton;
	private SidebarButton sidebar;

	@Provides
	GroupIronmanConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(GroupIronmanConfig.class);
	}

	@Override
	protected void startUp()
	{
		wsClient.registerMessage(VvgGroupIronmanMessage.class);
		// Member names only travel when some plugin asks for them (PartyDataService sends
		// CHARACTER_NAME only while subscribed). Without the Party plugin, that is us.
		partyDataService.subscribe(this, PartyDataType.CHARACTER_NAME);
		eventBus.register(group);
		syncReminder = new SyncReminder(this);
		syncRemindedThisLogin = false;
		overlayManager.add(syncReminder);
		for (MemberPlayerOverlay.Layer l : MemberPlayerOverlay.Layer.values())
		{
			MemberPlayerOverlay o = new MemberPlayerOverlay(client, config, () -> memberColours, l);
			memberOverlays.add(o);
			overlayManager.add(o);
		}
		panel = new GroupIronmanPanel(itemManager, skillIconManager, spriteManager, new GroupIronmanPanel.Actions()
		{
			@Override
			public void join()
			{
				clientThread.invokeLater(group::joinGroup);
			}

			@Override
			public void switchParty()
			{
				clientThread.invokeLater(group::switchToGroup);
			}

			@Override
			public void leave()
			{
				clientThread.invokeLater(group::leaveGroup);
			}

			@Override
			public void newKey()
			{
				group.newKey();
			}

			@Override
			public String groupKey()
			{
				return group.groupKey();
			}

			@Override
			public boolean pasteKey(String text)
			{
				// Pasting is the player's own click, so it joins once, right away.
				boolean saved = group.pasteKey(text);
				if (saved)
				{
					clientThread.invokeLater(group::joinGroup);
				}
				return saved;
			}

			@Override
			public void openSettings()
			{
				openOwnSettings();
			}

			@Override
			public void turnOnSharing()
			{
				group.turnOnSharing();
				// The player's own click, as Paste is: joins once, right away, now that sync is on.
				clientThread.invokeLater(group::joinGroup);
			}

			@Override
			public boolean[] quickValues()
			{
				return QuickSettings.read(config);
			}

			@Override
			public void setQuick(String key, boolean on)
			{
				configManager.setConfiguration(GroupIronmanConfig.GROUP, key, on);
			}

			@Override
			public boolean claim()
			{
				return group.claimLeadership();
			}

			@Override
			public boolean setEditor(String name, boolean editor)
			{
				return group.setEditor(name, editor);
			}

			@Override
			public GovernanceSync.SaveResult save(Map<String, Long> values)
			{
				return group.saveGroupSettings(values);
			}

			@Override
			public boolean shareWebhooks(boolean share)
			{
				return group.shareWebhooks(share);
			}

			@Override
			public void forgetLeader()
			{
				group.forgetLeader();
			}

			@Override
			public void optOut(GroupEvent.Type type, boolean overlay, boolean out)
			{
				group.optOut(type, overlay, out);
			}

			@Override
			public void optOutAll(boolean out)
			{
				group.optOutAll(out);
			}

			@Override
			public void openCompare()
			{
				group.openCompare();
			}

			@Override
			public void openShopping()
			{
				group.openShopping();
			}

			@Override
			public void gearShoppingList(String ask, String list, GearChecks.Plan plan, Consumer<String> done)
			{
				group.gearShoppingList(ask, list, plan, done);
			}

			@Override
			public void saveGearBook()
			{
				group.saveGearBook();
			}
		}, (task, delayMs) -> executor.schedule(task, delayMs, TimeUnit.MILLISECONDS), SwingUtilities::invokeLater);
		navButton = NavigationButton.builder()
			.tooltip(NAME)
			.icon(icon())
			.priority(9)
			.panel(panel)
			.build();
		final NavigationButton button = navButton;
		sidebar = new SidebarButton(() -> clientToolbar.addNavigation(button),
			() -> clientToolbar.removeNavigation(button));
		group.startUp(this::redraw, this::getPluginDirectory);
		events.startUp(group);
		eventBus.register(events);
		events.greetRunner();
		sidebar.startUp();
		redraw();

		// Installed or turned on mid-session: no LOGGED_IN is coming, so say it now.
		if (client.getGameState() == GameState.LOGGED_IN)
		{
			clientThread.invoke(this::postUpdateNotes);
		}
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() == GameState.LOGGED_IN)
		{
			postUpdateNotes();
		}
		else if (event.getGameState() == GameState.LOGIN_SCREEN)
		{
			syncRemindedThisLogin = false;
		}
	}

	/** Shows the sync-off banner while this member could join but has not, and says so in chat once per login. */
	@Subscribe
	public void onGameTick(GameTick tick)
	{
		SyncReminder reminder = syncReminder;
		if (reminder == null)
		{
			return;
		}
		boolean due = group.member() && SyncReminder.due(group.syncState());
		reminder.show(due);
		// The line points at the banner, so it waits until the banner is on screen, past "Click here to play".
		if (due && !syncRemindedThisLogin && reminder.drawn() && client.getWidget(InterfaceID.WELCOME_SCREEN, 0) == null)
		{
			syncRemindedThisLogin = true;
			chatMessageManager.queue(QueuedMessage.builder()
				.type(ChatMessageType.CONSOLE)
				.runeLiteFormattedMessage(new ChatMessageBuilder().append(ChatColorType.HIGHLIGHT)
					.append(NAME + ": ").append(ChatColorType.NORMAL).append(SyncReminder.CHAT).build())
				.build());
		}
	}

	/** The banner's "Join group sync": the player's own click, the same as the panel button. */
	@Subscribe
	public void onOverlayMenuClicked(OverlayMenuClicked click)
	{
		if (syncReminder != null && click.getOverlay() == syncReminder
			&& SyncReminder.JOIN.equals(click.getEntry().getOption()))
		{
			clientThread.invokeLater(group::joinGroup);
		}
	}

	/**
	 * Plain right-click on the sync-off banner: RuneLite shows overlay entries only with Shift held, so add
	 * "Join group sync" to the menu here whenever the mouse is over the banner. Client thread.
	 */
	@Subscribe
	public void onMenuOpened(MenuOpened event)
	{
		SyncReminder reminder = syncReminder;
		Point mouse = client.getMouseCanvasPosition();
		if (reminder == null || mouse == null || !reminder.offersJoinAt(mouse.getX(), mouse.getY()))
		{
			return;
		}
		client.getMenu().createMenuEntry(-1)
			.setOption(SyncReminder.JOIN)
			.setTarget(ColorUtil.wrapWithColorTag(NAME, JagexColors.MENU_TARGET))
			.setType(MenuAction.RUNELITE)
			.onClick(e -> clientThread.invokeLater(group::joinGroup));
	}

	/**
	 * Posts the welcome or "what's new" lines once per version (UpdateNotes), and
	 * stores the version as seen even with the setting off, so turning it on later
	 * does not bring back notes for an update long past. Client thread.
	 */
	private void postUpdateNotes()
	{
		final String lastSeen = config.lastSeenVersion();
		final String current = UpdateNotes.current();
		if (!UpdateNotes.needsRecord(lastSeen, current))
		{
			return;
		}
		configManager.setConfiguration(GroupIronmanConfig.GROUP, GroupIronmanConfig.KEY_LAST_SEEN_VERSION, current);
		postLines(UpdateNotes.toShow(lastSeen, config.showUpdateNotes(), current));
	}

	/** {@code ::whatsnew}: the update notes again, whatever the setting. */
	@Subscribe
	public void onCommandExecuted(CommandExecuted event)
	{
		if ("whatsnew".equalsIgnoreCase(event.getCommand()))
		{
			postLines(UpdateNotes.replay());
		}
	}

	private void postLines(List<String> lines)
	{
		for (int i = 0; i < lines.size(); i++)
		{
			final String message = new ChatMessageBuilder()
				.append(i == 0 ? ChatColorType.HIGHLIGHT : ChatColorType.NORMAL)
				.append(lines.get(i))
				.build();
			chatMessageManager.queue(QueuedMessage.builder()
				.type(ChatMessageType.CONSOLE)
				.runeLiteFormattedMessage(message)
				.build());
		}
	}

	@Override
	protected void shutDown()
	{
		if (syncReminder != null)
		{
			overlayManager.remove(syncReminder);
			syncReminder = null;
		}
		memberOverlays.forEach(overlayManager::remove);
		memberOverlays.clear();
		memberColours = Collections.emptyMap();
		wsClient.unregisterMessage(VvgGroupIronmanMessage.class);
		eventBus.unregister(events);
		events.shutDown();
		eventBus.unregister(group);
		group.shutDown();
		partyDataService.unsubscribe(this, PartyDataType.values());
		markers.clear();
		sidebar.shutDown();
		sidebar = null;
		panel = null;
		navButton = null;
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		// The plugin's own once-per-version bookkeeping changes nothing the features read.
		if (!GroupIronmanConfig.GROUP.equals(event.getGroup())
			|| GroupIronmanConfig.KEY_LAST_SEEN_VERSION.equals(event.getKey())
			|| GroupIronmanConfig.KEY_BOUND_GROUP.equals(event.getKey()))
		{
			return;
		}
		if (GroupIronmanConfig.KEY_GEAR_BOOK.equals(event.getKey()))
		{
			// The Gear tab's own saves land here too; a profile switch or settings reset brings a different value.
			group.reloadGearBook();
			redraw();
			return;
		}
		group.reloadConfig();
		events.reloadConfig();
		// The sidebar button stays whatever the switches say; the panel shows the change.
		redraw();
	}

	@Subscribe
	public void onPartyChanged(PartyChanged event)
	{
		group.onPartyChanged();
		redraw();
	}

	/**
	 * Opens this plugin's page in RuneLite's settings. Posts the event an overlay's
	 * "Configure" menu entry posts; RuneLite's ConfigPlugin handles it
	 * ({@code onOverlayMenuClicked}) by opening the settings panel on the overlay's
	 * plugin. The overlay is a stand-in that is never added or drawn.
	 */
	private void openOwnSettings()
	{
		Overlay self = new Overlay(this)
		{
			@Override
			public Dimension render(Graphics2D graphics)
			{
				return null;
			}
		};
		eventBus.post(new OverlayMenuClicked(new OverlayMenuEntry(MenuAction.RUNELITE_OVERLAY_CONFIG, "", NAME),
			self));
	}

	/** True while a redraw is already scheduled; further requests fold into it. */
	private final java.util.concurrent.atomic.AtomicBoolean redrawQueued = new java.util.concurrent.atomic.AtomicBoolean();

	/**
	 * Coalesces redraw requests: a burst of group events yields one render about 100 ms later, built from the
	 * state at that moment (latest wins).
	 */
	private void redraw()
	{
		if (!redrawQueued.compareAndSet(false, true))
		{
			return;
		}
		try
		{
			executor.schedule(() ->
			{
				redrawQueued.set(false);
				buildAndRender();
			}, 100, TimeUnit.MILLISECONDS);
		}
		catch (java.util.concurrent.RejectedExecutionException e)
		{
			redrawQueued.set(false);
		}
	}

	private void buildAndRender()
	{
		GroupIronmanPanel p = panel;
		if (p == null)
		{
			return;
		}
		GroupIronmanPanel.View view = new GroupIronmanPanel.View(group.syncState(), group.roster(), group.members(),
			group.lookup, group.switches(), group.regions(), group.since(), group.self(),
			group.presence(), settingsView(), group.anyOn(), group.sharingSettings());
		view.progress = group.progressView();
		view.compareInstalled = group.compareInstalled();
		view.shoppingInstalled = group.shoppingInstalled();
		view.shoppingLists = group.shoppingLists();
		view.gear = group.gearView();
		SwingUtilities.invokeLater(() -> p.render(view));
		updateMarkers();
	}

	/** The Settings tab's view, or null before group settings have started. */
	private GroupSettingsTab.View settingsView()
	{
		GroupGovernance g = group.governance();
		if (g == null)
		{
			return null;
		}
		String self = group.self();
		GroupSettingsSchema.Resolved values = group.groupValues();
		Map<String, Long> current = new TreeMap<>();
		for (GroupSettingsSchema.Setting s : GroupSettingsSchema.ALL)
		{
			current.put(s.key, values.value(s.key));
		}
		return GroupSettingsTab.View.of(g, self, group.members().names(), current, MemberPrefs.of(config),
			group.syncing()).runnerMissing(!events.runnerInstalled());
	}

	/** Markers only add points to the world map; they never open it (that stays the player's click). */
	private void updateMarkers()
	{
		memberColours = MemberColors.byKey(group.colourOrder());
		if (config.groupWorldMap() && config.groupShareStats() && group.syncing())
		{
			markers.update(group.roster().onlineStats(System.currentTimeMillis()), group.self(), memberColours);
		}
		else
		{
			markers.clear();
		}
	}

	static final String ICON_RESOURCE = "icon.png";
	static final int SIDEBAR_ICON_SIZE = 16;

	/** The sidebar icon: the packaged icon.png, scaled down to the 16x16 the sidebar draws. */
	static BufferedImage icon()
	{
		return ImageUtil.resizeImage(ImageUtil.loadImageResource(GroupIronmanPlugin.class, ICON_RESOURCE),
			SIDEBAR_ICON_SIZE, SIDEBAR_ICON_SIZE);
	}
}
