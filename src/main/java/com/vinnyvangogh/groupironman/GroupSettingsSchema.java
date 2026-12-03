package com.vinnyvangogh.groupironman;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.function.ToLongFunction;

/**
 * The settings a group shares: thresholds, which events post to Discord and
 * show as overlays, the daily digest, Easter eggs, quiet hours and the
 * offline grace. Each is one number (switches are 0 or 1) under a key, and
 * each knows how to read its value from a member's own config, which is how
 * a group's first settings are seeded from the leader's (and what a member
 * uses while their group has none). The how-to-post settings are Discord
 * Runner's: they start at {@link #OWN} ("each member's own") and reach Runner
 * only once the leader picks a value.
 *
 * <p><b>What is not here, on purpose.</b> Webhook URLs, the mention, "Post to
 * Discord" itself and every "Share ..." switch stay each member's own: they
 * are where a member's posts go and what of theirs leaves their client, and a
 * webhook is a secret. {@code GroupSettingsSchemaTest} checks no key here
 * names one. The one way a webhook reaches members is the leader's own
 * opt-in, "Share webhooks with the group": a separate document signed by the
 * leader only ({@link GroupWebhooks}), never these settings, which editors sign too.
 */
final class GroupSettingsSchema
{
	static final String THRESHOLDS = "What counts";
	static final String DISCORD = "Discord: which events";
	static final String OVERLAY = "Overlays: which events";
	static final String DIGEST = "Daily digest";
	static final String TIMING = "Discord timing and extras";
	static final String HOW_TO_POST = "Discord: how to post";

	/**
	 * A how-to-post value meaning "each member's own": the leader has not chosen, so it is not sent and each
	 * member's Discord Runner keeps its own setting. Every how-to-post setting starts here.
	 */
	static final long OWN = -1;
	static final String OWN_LABEL = "Each member's own";

	/** One shared setting. */
	static final class Setting
	{
		final String key;
		final String label;
		final String section;
		/** A switch, 0 or 1. */
		final boolean flag;
		final long min;
		final long max;
		final ToLongFunction<GroupIronmanConfig> seed;
		/** A pick from a list: the label of each value from {@link #min} up, else null. */
		final List<String> choices;

		private Setting(String key, String label, String section, boolean flag, long min, long max,
			ToLongFunction<GroupIronmanConfig> seed, List<String> choices)
		{
			this.key = key;
			this.label = label;
			this.section = section;
			this.flag = flag;
			this.min = min;
			this.max = max;
			this.seed = seed;
			this.choices = choices;
		}

		long clamp(long value)
		{
			return Math.max(min, Math.min(max, value));
		}

		/** {@code value} as the panel and the history name it. */
		String display(long value)
		{
			long v = clamp(value);
			if (choices != null)
			{
				return choices.get((int) (v - min));
			}
			return v == OWN && min == OWN ? OWN_LABEL : String.valueOf(v);
		}
	}

	/**
	 * Logins and logouts post to Discord by this member's own "Online status"
	 * (posts or the live board), never by a group switch: one member per Group
	 * webhook keeps the board, and a group switch would post beside it.
	 */
	static final GroupEvent.Type OWN_DISCORD = GroupEvent.Type.ONLINE;
	/** "Post events for members without the plugin" ({@link GroupBroadcasts}), on by default. */
	static final String NO_PLUGIN_EVENTS = "discordNoPluginEvents";
	/** "Post every N waves" for wave activities ({@link WaveTracker}); 0 posts the final boss waves only. */
	static final String WAVE_EVERY = "eventWaveEvery";

	/** The group's "Online status" as {@link OnlineStatus#ordinal()}: 0 posts, 1 live board, 2 off. */
	static final String ONLINE_STATUS = "discordOnlineStatus";

	// How to post: Discord Runner's settings, which the leader may choose for the whole group (contract v1.1,
	// settings.howToPost). Each starts at OWN. Keys are new, so no stored value or older client reads them.
	static final String COMBINE_LEVELS = "post.combineLevels";
	static final String GROUP_POSTS = "post.groupPosts";
	/** 0 rich embed: Discord Runner posts embeds only, so the leader's one choice is embed. */
	static final String STYLE = "post.style";
	static final String SCREENSHOT = "post.screenshot";
	static final String PICKUP_SHOT = "post.pickupShot";
	static final String PICKUP_MINUTES = "post.pickupMinutes";
	/** 0 where I died, 1 current view, 2 none. */
	static final String GRAVE_SHOT = "post.graveShot";
	static final String REPOST_BOARD = "post.repostBoard";

	private static final List<String> ON_OFF = Arrays.asList(OWN_LABEL, "Off", "On");
	private static final long GP_MAX = Integer.MAX_VALUE;
	private static final Map<String, Setting> BY_KEY = new LinkedHashMap<>();
	/** In the order the panel lists them. */
	static final List<Setting> ALL;

	static
	{
		number("eventDropMinValue", "Valuable drop at least (gp)", 0, GP_MAX, GroupIronmanConfig::eventDropMinValue);
		number("eventStorageMinValue", "Big storage move at least (gp)", 0, GP_MAX,
			GroupIronmanConfig::eventStorageMinValue);
		number("eventLevelMin", "Level ups from level", 1, 99, GroupIronmanConfig::eventLevelMin);
		number("eventLevelEvery", "Post every N levels", 1, 98, GroupIronmanConfig::eventLevelEvery);
		number("eventBackAfterDays", "Back after (days)", 1, 365, GroupIronmanConfig::eventBackAfterDays);
		number("eventClueMinValue", "Clue reward at least (gp)", 0, GP_MAX, GroupIronmanConfig::eventClueMinValue);
		number("eventKcEvery", "Kill count milestone every", 0, 100_000, GroupIronmanConfig::eventKcEvery);
		number("eventGravestoneWarnMinutes", "Gravestone warning (minutes left)", 1, 14,
			GroupIronmanConfig::eventGravestoneWarnMinutes);
		number(WAVE_EVERY, "Post every N waves", 0, 100, GroupIronmanConfig::eventWaveEvery);

		for (GroupEvent.Type t : GroupEvent.Type.values())
		{
			if (t != OWN_DISCORD)
			{
				flag(discordKey(t), EventText.title(t), DISCORD, EventSettings.DISCORD.get(t));
			}
		}
		for (GroupEvent.Type t : GroupEvent.Type.values())
		{
			flag(overlayKey(t), EventText.title(t), OVERLAY, EventSettings.OVERLAY.get(t));
		}
		for (GroupEvent.Category c : GroupEvent.Category.values())
		{
			flag(digestKey(c), title(c.name()), DIGEST, EventSettings.DIGEST.get(c));
		}

		timing("discordDigestHour", "Digest hour", 0, 23, GroupIronmanConfig::discordDigestHour);
		timing("discordQuietStart", "Quiet hours from", 0, 23, GroupIronmanConfig::discordQuietStart);
		timing("discordQuietEnd", "Quiet hours until", 0, 23, GroupIronmanConfig::discordQuietEnd);
		timing("discordOfflineGrace", "Offline grace (minutes)", 0, 10, GroupIronmanConfig::discordOfflineGrace);
		timing(ONLINE_STATUS, "Online status (0 posts, 1 live board, 2 off)", 0, OnlineStatus.values().length - 1,
			c -> c.discordOnlineStatus() == null ? 0 : c.discordOnlineStatus().ordinal());
		flag("discordEasterEggs", "Easter eggs", TIMING, GroupIronmanConfig::discordEasterEggs);
		timing("discordLegendAt", "Legend at (gp)", 0, GP_MAX, GroupIronmanConfig::discordLegendAt);
		timing("discordFreeloaderAt", "Freeloader at (gp)", 0, GP_MAX, GroupIronmanConfig::discordFreeloaderAt);
		flag(NO_PLUGIN_EVENTS, "Post events for members without the plugin", TIMING,
			GroupIronmanConfig::discordNoPluginEvents);

		howToPost(COMBINE_LEVELS, "Combine level-ups (minutes)", 240, null);
		howToPost(GROUP_POSTS, "Group posts (minutes)", 240, null);
		howToPost(STYLE, "Post style", 0, Arrays.asList(OWN_LABEL, "Rich embed"));
		howToPost(SCREENSHOT, "Attach a screenshot", 1, ON_OFF);
		howToPost(PICKUP_SHOT, "Add picked-up screenshot", 1, ON_OFF);
		howToPost(PICKUP_MINUTES, "Pickup wait (minutes)", 30, null);
		howToPost(GRAVE_SHOT, "Grave picture", 2, Arrays.asList(OWN_LABEL, "Where I died", "Current view", "None"));
		howToPost(REPOST_BOARD, "Repost board daily", 1, ON_OFF);

		ALL =Collections.unmodifiableList(new ArrayList<>(BY_KEY.values()));
	}

	private GroupSettingsSchema()
	{
	}

	private static void number(String key, String label, long min, long max, ToLongFunction<GroupIronmanConfig> seed)
	{
		add(new Setting(key, label, THRESHOLDS, false, min, max, seed, null));
	}

	private static void timing(String key, String label, long min, long max, ToLongFunction<GroupIronmanConfig> seed)
	{
		add(new Setting(key, label, TIMING, false, min, max, seed, null));
	}

	private static void flag(String key, String label, String section, Predicate<GroupIronmanConfig> seed)
	{
		add(new Setting(key, label, section, true, 0, 1, c -> seed.test(c) ? 1 : 0, null));
	}

	/**
	 * A how-to-post setting: {@link #OWN} up to {@code max}, starting at {@link #OWN} (this build's config holds
	 * no value for it: the member's own is in Discord Runner).
	 */
	private static void howToPost(String key, String label, long max, List<String> choices)
	{
		add(new Setting(key, label, HOW_TO_POST, false, OWN, max, c -> OWN,
			choices == null ? null : Collections.unmodifiableList(choices)));
	}

	private static void add(Setting s)
	{
		if (BY_KEY.put(s.key, s) != null)
		{
			throw new IllegalStateException("duplicate group setting " + s.key);
		}
	}

	private static String title(String enumName)
	{
		String lower = enumName.toLowerCase(Locale.ROOT).replace('_', ' ');
		return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
	}

	static String discordKey(GroupEvent.Type type)
	{
		return "discord." + type.code;
	}

	static String overlayKey(GroupEvent.Type type)
	{
		return "overlay." + type.code;
	}

	static String digestKey(GroupEvent.Category category)
	{
		return "digest." + category.name().toLowerCase(Locale.ROOT);
	}

	/** Null for a key this build does not know. */
	static Setting get(String key)
	{
		return BY_KEY.get(key);
	}

	/** Every group setting as {@code config} has it: what the first save publishes. */
	static Map<String, Long> seed(GroupIronmanConfig config)
	{
		Map<String, Long> out = new TreeMap<>();
		for (Setting s : ALL)
		{
			out.put(s.key, s.clamp(s.seed.applyAsLong(config)));
		}
		return out;
	}

	/** Known keys only, each clamped to its range: what a received document is reduced to. */
	static Map<String, Long> sanitize(Map<String, Long> values)
	{
		Map<String, Long> out = new TreeMap<>();
		for (Map.Entry<String, Long> e : values.entrySet())
		{
			Setting s = BY_KEY.get(e.getKey());
			if (s != null && e.getValue() != null)
			{
				out.put(s.key, s.clamp(e.getValue()));
			}
		}
		return out;
	}

	/** The value of each group setting now: the group's when it has settings, else this member's own config. */
	static final class Resolved
	{
		private final GroupIronmanConfig config;
		private final Map<String, Long> group;

		Resolved(GroupIronmanConfig config, GroupSettings settings)
		{
			this.config = config;
			this.group = settings == null ? Collections.emptyMap() : settings.values;
		}

		long value(String key)
		{
			Setting s = BY_KEY.get(key);
			if (s == null)
			{
				throw new IllegalArgumentException("not a group setting: " + key);
			}
			Long v = group.get(key);
			return v != null ? s.clamp(v) : s.clamp(s.seed.applyAsLong(config));
		}

		int intValue(String key)
		{
			return (int) Math.min(Integer.MAX_VALUE, value(key));
		}

		boolean on(String key)
		{
			return value(key) != 0;
		}
	}
}
