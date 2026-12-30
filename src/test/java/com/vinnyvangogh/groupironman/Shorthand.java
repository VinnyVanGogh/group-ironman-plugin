package com.vinnyvangogh.groupironman;

import com.google.gson.Gson;
import java.awt.Point;
import java.awt.image.BufferedImage;
import java.time.ZoneId;
import java.util.*;
import java.util.List;
import java.util.function.Consumer;
import net.runelite.client.ui.overlay.components.PanelComponent;

/**
 * Shorter ways to call the plugin, for tests that do not care about every argument: each fills in the usual value for
 * the rest. The plugin itself never needs these, so they live here and not in its code, where they would count
 * against the Plugin Hub's size limit.
 */
final class Shorthand
{
	static final MemberStatus NO_STATUS = MemberStatus.of(false, 0, false, false);
	static final FindFilter RUNES_ANYWHERE = anywhere(FindQuick.Kind.RUNES);
	static final FindFilter FOOD = anywhere(FindQuick.Kind.FOOD);
	static final FindFilter TELEPORTS = anywhere(FindQuick.Kind.TELEPORTS);
	/** Runs each task at once, on the caller's thread. */
	static final RedrawCoalescer.Scheduler DIRECT = (task, delayMs) -> task.run();
	/** Draws no pictures. */
	static final BoxIcons.Source NO_ICONS = new BoxIcons.Source()
	{
		@Override
		public BufferedImage skill(String name)
		{
			return null;
		}

		@Override
		public BufferedImage item(int id)
		{
			return null;
		}
	};

	private Shorthand()
	{
	}

	private static FindFilter anywhere(FindQuick.Kind kind)
	{
		return new FindFilter(kind, FindQuick.ANY, null);
	}

	// ---- What a member carries ----

	static GroupCodec.Carried carried(Map<Integer, Integer> inventory, Map<Integer, Integer> worn)
	{
		return carried(inventory, worn, Collections.emptyList());
	}

	static GroupCodec.Carried carried(Map<Integer, Integer> inventory, Map<Integer, Integer> worn,
		List<GroupCodec.Slot> slots)
	{
		return carried(inventory, worn, slots, Collections.emptyMap());
	}

	static GroupCodec.Carried carried(Map<Integer, Integer> inventory, Map<Integer, Integer> worn,
		List<GroupCodec.Slot> slots, Map<SkillingContainer, GroupCodec.Held> contents)
	{
		return new GroupCodec.Carried(inventory, worn, slots, contents, Collections.emptyMap());
	}

	static String encodeCarried(Gson gson, Map<Integer, Integer> inventory, Map<Integer, Integer> worn)
	{
		return GroupCodec.encodeCarried(gson, carried(inventory, worn));
	}

	static String encodeCarried(Gson gson, Map<Integer, Integer> inventory, Map<Integer, Integer> worn,
		List<GroupCodec.Slot> slots)
	{
		return GroupCodec.encodeCarried(gson, carried(inventory, worn, slots));
	}

	/** How much {@code container} holds; -1 when not known. */
	static int inside(GroupCodec.Carried carried, SkillingContainer container)
	{
		GroupCodec.Held held = container == null ? null : carried.contents.get(container);
		return held == null ? -1 : held.count;
	}

	/** A chat line about a container with no varbit count beside it. */
	static boolean message(ContainerContents contents, String message)
	{
		return contents.message(message, Integer.MIN_VALUE);
	}

	// ---- The panel's models ----

	static GridFilter filter(String query)
	{
		return new GridFilter(query, ItemCategory.ALL, false);
	}

	static PanelModel.ItemCell cell(int id, String name, long quantity, long value)
	{
		return new PanelModel.ItemCell(id, name, quantity, value, -1, Collections.emptyList(), 0, false, 0);
	}

	static List<PanelModel.ItemCell> cells(Map<Integer, Integer> counts, ItemLookup items, String query,
		boolean byValue)
	{
		return PanelModel.cells(counts, items, filter(query), byValue);
	}

	static List<PanelModel.BankCard> banks(GroupRoster group, ItemLookup items, String query, long now)
	{
		return PanelModel.banks(group, items, filter(query), now);
	}

	static List<PanelModel.MemberCard> members(GroupRoster group, Collection<String> roster, RegionNames regions,
		ItemLookup items, String self, long now)
	{
		return PanelModel.members(group, roster, regions, items, self, GamePresence.UNKNOWN, now);
	}

	static List<PanelModel.FindRow> find(String query, GroupRoster group, ItemLookup items, long now)
	{
		return find(query, group, items, now, "");
	}

	static List<PanelModel.FindRow> find(String query, GroupRoster group, ItemLookup items, long now, String self)
	{
		return PanelModel.find(query, group, items, now, self, FindFilter.NONE);
	}

	static ActivityLog.Filter logFilter(String query, Set<GroupEvent.Category> categories, String member,
		ActivityLog.Range range)
	{
		return new ActivityLog.Filter(query, categories, member, range, false);
	}

	static ActivityLog.Row logRow(GroupEvent e, ItemLookup items, long now, ZoneId zone)
	{
		return new ActivityLog.Row(e, items, now, zone, false);
	}

	/** Who holds an item as plain lines, "Shark: Alex bank 12 (2h ago), Sam worn 1", one per item name. */
	static List<String> search(String query, List<GroupSearch.Source> sources, ItemLookup items, long now)
	{
		Map<String, List<String>> lines = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
		for (GroupSearch.Hit h : GroupSearch.hits(query, sources, items))
		{
			String when = h.seenAt < 0 ? "" : " (" + BoostText.ago(now, h.seenAt) + ")";
			lines.computeIfAbsent(h.name, k -> new ArrayList<>())
				.add(h.member + " " + h.where + " " + items.amount(h.quantity) + when);
		}
		List<String> out = new ArrayList<>();
		lines.forEach((name, holders) -> out.add(name + ": " + String.join(", ", holders)));
		return out;
	}

	static GearChecks.Rule gearRule(String id)
	{
		return GearChecks.RULES.stream().filter(r -> r.id.equals(id)).findFirst().orElse(null);
	}

	static List<GearChecks.Line> gearCheck(GearChecks.Rule rule, Map<Integer, Integer> inventory,
		Map<Integer, Integer> worn, List<GroupSearch.Source> sources, String self, ItemLookup lookup)
	{
		return GearChecks.check(rule, inventory, worn, sources, self, lookup, Collections.emptyMap());
	}

	/** The Gear tab's view for a player who carries nothing, in a group that shares nothing. */
	static GearTab.View gearView(String self, int region, ItemLookup items)
	{
		return new GearTab.View(self, region, Collections.emptyMap(), Collections.emptyMap(), Collections.emptyList(),
			items, Collections.emptyMap());
	}

	// ---- Events and what is posted ----

	static EventRouter router(Consumer<GroupEvent> discord, Consumer<GroupEvent> overlay)
	{
		return router(discord, overlay, e ->
		{
		});
	}

	static EventRouter router(Consumer<GroupEvent> discord, Consumer<GroupEvent> overlay, Consumer<GroupEvent> digest)
	{
		return new EventRouter(discord, overlay, digest, e ->
		{
		});
	}

	static EventSettings events(GroupIronmanConfig config)
	{
		return events(config, new GroupSettingsSchema.Resolved(config, null), MemberPrefs.NONE);
	}

	static EventSettings events(GroupIronmanConfig config, GroupSettingsSchema.Resolved values, MemberPrefs prefs)
	{
		return EventSettings.from(config, values, prefs, config.discordOnlineStatus());
	}

	static EventSettings events(Set<GroupEvent.Type> discord, Set<GroupEvent.Type> overlay, long dropMin,
		long storageMin, int levelMin, int backAfterDays, boolean share)
	{
		return events(discord, overlay, dropMin, storageMin, levelMin, backAfterDays, share, 0, 100, 5,
			EnumSet.noneOf(GroupEvent.Category.class), 20);
	}

	static EventSettings events(Set<GroupEvent.Type> discord, Set<GroupEvent.Type> overlay, long dropMin,
		long storageMin, int levelMin, int backAfterDays, boolean share, long clueMin, int kcEvery,
		int graveWarnMinutes, Set<GroupEvent.Category> digest, int digestHour)
	{
		return new EventSettings(discord, overlay, dropMin, storageMin, levelMin, backAfterDays, share, clueMin,
			kcEvery, graveWarnMinutes, digest, digestHour, 1, EnumSet.noneOf(GroupEvent.Type.class), true);
	}

	/** {@code s} with another lowest level to post and "post every N levels". */
	static EventSettings levels(EventSettings s, int min, int every)
	{
		return new EventSettings(s.discord, s.overlay, s.dropMin, s.storageMin, min, s.backAfterDays, s.share,
			s.clueMin, s.kcEvery, s.graveWarnMinutes, s.digest, s.digestHour, every, s.noPost, s.log);
	}

	static Map<String, Object> runnerSettings(EventSettings s, int quietStart, int quietEnd, int offlineGraceMinutes,
		EasterEggs.Settings eggs, OnlineStatus online, GroupWebhooks shared)
	{
		return DiscordRunner.settings(s, quietStart, quietEnd, offlineGraceMinutes, eggs, online, shared,
			Collections.emptyMap());
	}

	static boolean anyWebhook(Webhooks hooks)
	{
		return Arrays.stream(Webhook.values()).anyMatch(w -> hooks.url(w) != null);
	}

	static String boardLines(GroupMembers roster, Map<String, Long> heard, Map<String, MemberStats> stats,
		BoardLines.Self self, long now)
	{
		return boardLines(roster, heard, stats, self, GamePresence.UNKNOWN, now);
	}

	static String boardLines(GroupMembers roster, Map<String, Long> heard, Map<String, MemberStats> stats,
		BoardLines.Self self, GamePresence game, long now)
	{
		return boardLines(roster, heard, Collections.emptyMap(), stats, self, game, now);
	}

	static String boardLines(GroupMembers roster, Map<String, Long> heard, Map<String, LastSeen> seen,
		Map<String, MemberStats> stats, BoardLines.Self self, GamePresence game, long now)
	{
		return BoardLines.lines(roster, heard, seen, stats, self, game, Collections.emptyMap(), now);
	}

	// ---- The rest ----

	static Point place(Point head, int canvasW, int canvasH, int w, int h)
	{
		return BannerAnchor.place(head, null, canvasW, canvasH, w, h);
	}

	static void buildBox(PanelComponent panel, Map<String, Integer> online, Map<String, ActivityState> activities,
		List<GroupBoxOverlay.EventLine> events, BoxSize size, BoxIcons.Source icons)
	{
		GroupBoxOverlay.build(panel, online, activities, Collections.emptyMap(), events, size, icons,
			EmptyBox.CLASSIC);
	}

	static String writeCache(Gson gson, GroupRoster roster)
	{
		return writeCache(gson, roster, null);
	}

	static String writeCache(Gson gson, GroupRoster roster, String webhooks)
	{
		return GroupCache.write(gson, roster, webhooks, null);
	}

	/** Every shared setting's value as {@code config} has it: what a group starts from. */
	static Map<String, Long> seed(GroupIronmanConfig config)
	{
		Map<String, Long> out = new TreeMap<>();
		for (GroupSettingsSchema.Setting s : GroupSettingsSchema.ALL)
		{
			out.put(s.key, s.clamp(s.seed.applyAsLong(config)));
		}
		return out;
	}

	static GroupGovernance.Role role(GroupGovernance governance, String name)
	{
		GroupRoles roles = governance.roles();
		return roles == null ? GroupGovernance.Role.MEMBER : roles.isLeader(name) ? GroupGovernance.Role.LEADER
			: roles.editorKey(name) != null ? GroupGovernance.Role.EDITOR : GroupGovernance.Role.MEMBER;
	}

	/** Bank, storage, stats and carried items as given; extras and events off. */
	static GroupOutbox.Switches switches(boolean bank, boolean storage, boolean stats, boolean carried)
	{
		return new GroupOutbox.Switches(bank, storage, stats, carried, false, false);
	}

	static void succeeded(HiscoreBook book, String name, Map<String, Integer> levels, long now)
	{
		book.succeeded(name, levels, null, now);
	}

	static void restore(HiscoreBook book, String name, long at, Map<String, Integer> levels)
	{
		book.restore(name, at, levels, null);
	}

	static PersonalBests bests(MemberProgressBook book, String member)
	{
		return book.allBests().getOrDefault(member, PersonalBests.EMPTY);
	}

	/** Kills of {@code boss} counted since its last unique. */
	static int kills(DryStreak streaks, String boss)
	{
		return streaks.kills.getOrDefault(DryStreak.key(boss), 0);
	}

	static boolean needsRecord(String lastSeen)
	{
		return UpdateNotes.needsRecord(lastSeen, UpdateNotes.VERSION);
	}

	static List<String> toShow(String lastSeen, boolean enabled)
	{
		return UpdateNotes.toShow(lastSeen, enabled, UpdateNotes.VERSION);
	}
}
