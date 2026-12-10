package com.vinnyvangogh.groupironman;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.runelite.client.events.PluginMessage;

/**
 * GIM's side of the Discord Runner contract (docs/contracts/discord-runner-v1.md): every Discord post is the
 * separate Discord Runner plugin's. GIM decides what happened and whether this client is the one to post it (own
 * events, the leader's board, the one plugin user who posts for members without it), then hands it over as a
 * RuneLite {@link PluginMessage} on the injected event bus. No reflection, no shared classes: the contract is
 * the namespace, the message names and the JSON-shaped maps documented there.
 *
 * <p>The builders are pure and static, so {@code DiscordRunnerContractTest} checks each message against the
 * shared fixtures. Any thread: the bus posts synchronously on the caller's thread.
 */
final class DiscordRunner
{
	static final String NAMESPACE = "discord-runner";
	static final int VERSION = 1;
	static final String SOURCE = "gim-utilities";
	/** What Discord Runner puts in {@code source} on the messages it sends. */
	static final String RUNNER = "discord-runner";
	/** The one line GIM shows while Discord Runner has not answered. */
	static final String INSTALL_HINT = "Install Discord Runner to post to Discord";

	// GIM to Discord Runner.
	static final String HELLO = "hello";
	static final String EVENT = "event";
	static final String BOARD = "board";
	static final String SETTINGS = "settings";
	static final String CAPTURE = "capture";
	static final String RELEASE = "release";
	static final String LEGACY = "legacy";
	/** Both ways: the sender is stopping. */
	static final String BYE = "bye";
	// Discord Runner to GIM.
	static final String READY = "ready";

	/** {@code screenshot}: none, the next frame, or the frame held under {@link #GRAVE}. */
	static final String SHOT_NONE = "none";
	static final String SHOT_FRAME = "frame";
	/** The capture key for the death frame the gravestone warning may attach. */
	static final String GRAVE = "grave";

	private final Consumer<Object> bus;
	private volatile boolean installed;
	private volatile boolean enabled;
	private volatile String runnerVersion = "";
	/** Last data sent per message name, for the ones sent only when changed. Guarded by this. */
	private final Map<String, Map<String, Object>> lastSent = new HashMap<>();

	DiscordRunner(Consumer<Object> bus)
	{
		this.bus = bus;
	}

	/** Discord Runner answered and has not said bye. */
	boolean installed()
	{
		return installed;
	}

	/** Discord Runner is installed and its own "Post to Discord" switch is on. */
	boolean posting()
	{
		return installed && enabled;
	}

	/** Why a Discord post for {@code type} would not go out, or null when it can (or Discord is unused). Never names any URL or token. */
	static String skipReason(boolean installed, boolean posting, boolean legacyDiscord, Webhooks hooks,
		GroupEvent.Type type)
	{
		Webhook h = Webhook.of(type);
		boolean hasUrl = hooks != null && hooks.url(h) != null;
		if (!installed)
		{
			return legacyDiscord || hasUrl ? INSTALL_HINT : null;
		}
		if (!posting)
		{
			return hasUrl ? "'Post to Discord' is off in Discord Runner" : null;
		}
		return hasUrl ? null : "no valid " + h.label + " or main webhook in Discord Runner";
	}

	String runnerVersion()
	{
		return runnerVersion;
	}

	void send(String name, Map<String, Object> data)
	{
		bus.accept(new PluginMessage(NAMESPACE, name, data));
	}

	/** Sends {@code data} only when it differs from the last one sent under {@code name}. */
	void sendIfChanged(String name, Map<String, Object> data)
	{
		synchronized (this)
		{
			if (data.equals(lastSent.get(name)))
			{
				return;
			}
			lastSent.put(name, data);
		}
		send(name, data);
	}

	/**
	 * A message from Discord Runner. Returns its webhooks when it is a {@link #READY} (so the caller can share them
	 * and resend its state); {@link Webhooks#NONE} for a {@link #BYE}; null for anything else, ours included.
	 */
	Webhooks receive(PluginMessage m)
	{
		Map<String, Object> data = m.getData();
		if (!NAMESPACE.equals(m.getNamespace()) || data == null || !RUNNER.equals(data.get("source")))
		{
			return null;
		}
		if (BYE.equals(m.getName()))
		{
			installed = false;
			enabled = false;
			forget();
			return Webhooks.NONE;
		}
		if (!READY.equals(m.getName()))
		{
			return null;
		}
		installed = true;
		enabled = Boolean.TRUE.equals(data.get("enabled"));
		runnerVersion = String.valueOf(data.getOrDefault("version", ""));
		// A (re)started Discord Runner holds nothing yet: everything is sent again.
		forget();
		return webhooks(data.get("channels"));
	}

	private synchronized void forget()
	{
		lastSent.clear();
	}

	/** {@code channels} of a {@link #READY}: webhook name to {@code url}, {@code poster} and {@code name}. */
	static Webhooks webhooks(Object channels)
	{
		if (!(channels instanceof Map))
		{
			return Webhooks.NONE;
		}
		Map<Webhook, Webhooks.Setting> out = new EnumMap<>(Webhook.class);
		for (Webhook w : Webhook.values())
		{
			Object c = ((Map<?, ?>) channels).get(w.name());
			if (c instanceof Map)
			{
				Map<?, ?> s = (Map<?, ?>) c;
				out.put(w, new Webhooks.Setting(text(s.get("url")), poster(s.get("poster")), text(s.get("name"))));
			}
		}
		return new Webhooks(out);
	}

	private static String text(Object o)
	{
		return o instanceof String ? (String) o : "";
	}

	private static DiscordPosterName poster(Object o)
	{
		for (DiscordPosterName p : DiscordPosterName.values())
		{
			if (p.name().equals(o))
			{
				return p;
			}
		}
		return DiscordPosterName.WEBHOOK;
	}

	// ---- Message builders ----

	private static Map<String, Object> map(Object... kv)
	{
		Map<String, Object> m = new LinkedHashMap<>();
		for (int i = 0; i < kv.length; i += 2)
		{
			m.put((String) kv[i], kv[i + 1]);
		}
		return m;
	}

	private static Map<String, Object> envelope(Object... kv)
	{
		Map<String, Object> m = map("v", VERSION, "source", SOURCE);
		for (int i = 0; i < kv.length; i += 2)
		{
			m.put((String) kv[i], kv[i + 1]);
		}
		return m;
	}

	static Map<String, Object> hello(String version)
	{
		return envelope("version", version);
	}

	static Map<String, Object> bye()
	{
		return envelope();
	}

	/**
	 * One event. {@code post}: post it now; {@code digest}: a line for its category's daily digest; {@code attach}:
	 * not a post of its own, it joins this member's open moment (a storage visit's summary under a big move).
	 */
	static Map<String, Object> event(GroupEvent e, ItemLookup lookup, boolean post, boolean digest, boolean attach)
	{
		List<Object> fields = new ArrayList<>();
		if (!e.items.isEmpty())
		{
			fields.add(map("name", "Items", "value", EventText.items(e, lookup), "inline", false));
		}
		return envelope("channel", Webhook.of(e.type).name(), "title", EventText.title(e),
			"text", EventText.describe(e, lookup), "fields", fields, "iconItemId", mostValuable(e.items, lookup),
			"screenshot", screenshot(e), "mergeKey", e.member, "mention", e.type.big,
			"post", post, "digest", digest, "attach", attach, "event", eventData(e, lookup));
	}

	/** Never a frame of this screen for another member's moment, or for a login; a gravestone may take the death's. */
	static String screenshot(GroupEvent e)
	{
		if (e.broadcast || e.type == GroupEvent.Type.ONLINE || e.type == GroupEvent.Type.EVERYONE_ONLINE)
		{
			return SHOT_NONE;
		}
		return e.type == GroupEvent.Type.GRAVESTONE_EXPIRING ? GRAVE : SHOT_FRAME;
	}

	private static Integer mostValuable(Map<Integer, Integer> items, ItemLookup lookup)
	{
		Integer best = null;
		long bestValue = -1;
		for (Map.Entry<Integer, Integer> i : items.entrySet())
		{
			long value = lookup.price(i.getKey()) * i.getValue();
			if (value > bestValue)
			{
				best = i.getKey();
				bestValue = value;
			}
		}
		return best;
	}

	/** Every {@link GroupEvent} field, with each item's name and price, so Discord Runner renders what GIM did. */
	static Map<String, Object> eventData(GroupEvent e, ItemLookup lookup)
	{
		return map("type", e.type.name(), "code", e.type.code, "category", e.type.category.name(), "at", e.at,
			"member", e.member, "text", e.text, "detail", e.detail, "number", e.number, "previous", e.previous,
			"world", e.world, "location", e.location, "broadcast", e.broadcast,
			"items", items(e.items, lookup), "taken", items(e.taken, lookup));
	}

	private static List<Object> items(Map<Integer, Integer> items, ItemLookup lookup)
	{
		List<Object> out = new ArrayList<>();
		for (Map.Entry<Integer, Integer> i : items.entrySet())
		{
			out.add(map("id", i.getKey(), "quantity", i.getValue(),
				"name", lookup.name(i.getKey()), "price", lookup.price(i.getKey())));
		}
		return out;
	}

	/**
	 * The live board: {@code keep}, this client keeps it (GIM's rule: the board is on, the Online status webhook
	 * is set, and on a shared webhook only the leader); {@code settled}, the inputs that pick the webhook are in;
	 * {@code lines}, one per member, empty while not kept.
	 */
	static Map<String, Object> board(boolean keep, boolean settled, String lines)
	{
		return envelope("channel", Webhook.ONLINE.name(), "keep", keep, "settled", settled, "lines", keep ? lines : "");
	}

	/**
	 * The group's settings that shape Discord posts. They are the group's (the leader's, signed and shared over
	 * the party), so GIM resolves them and Discord Runner only reads them.
	 */
	static Map<String, Object> settings(EventSettings s, int quietStart, int quietEnd, int offlineGraceMinutes,
		EasterEggs.Settings eggs, OnlineStatus online, GroupWebhooks shared)
	{
		return settings(s, quietStart, quietEnd, offlineGraceMinutes, eggs, online, shared, Collections.emptyMap());
	}

	/**
	 * As above, plus (contract v1.1) {@code howToPost}: the how-to-post choices the leader made for the group
	 * ({@link #howToPost}). Left out when the leader made none, so the message is v1's exactly; an older Discord
	 * Runner ignores the field and keeps its own values.
	 */
	static Map<String, Object> settings(EventSettings s, int quietStart, int quietEnd, int offlineGraceMinutes,
		EasterEggs.Settings eggs, OnlineStatus online, GroupWebhooks shared, Map<String, Object> howToPost)
	{
		Map<String, Object> m = envelope("discordTypes", names(GroupEvent.Type.values(), s.discord),
			"digestCategories", names(GroupEvent.Category.values(), s.digest), "digestHour", s.digestHour,
			"quietStart", quietStart, "quietEnd", quietEnd, "offlineGraceMinutes", offlineGraceMinutes,
			"onlineStatus", online == null ? OnlineStatus.POSTS.name() : online.name(),
			"dropMin", s.dropMin, "storageMin", s.storageMin, "clueMin", s.clueMin,
			"easterEggs", map("on", eggs.on, "legendAt", eggs.legendAt, "freeloaderAt", eggs.freeloaderAt),
			"shared", shared(shared));
		if (!howToPost.isEmpty())
		{
			m.put("howToPost", howToPost);
		}
		return m;
	}

	private static final String[] GRAVE_SHOTS = {"DEATH", "CURRENT", "NONE"};

	/**
	 * The group's how-to-post choices as Discord Runner reads them: one field per setting the leader chose, none
	 * for one left to each member ({@link GroupSettingsSchema#OWN}). Names and values follow Runner's own settings
	 * (docs/contracts/discord-runner-v1.md, "settings").
	 */
	static Map<String, Object> howToPost(GroupSettingsSchema.Resolved v)
	{
		Map<String, Object> m = new LinkedHashMap<>();
		minutes(m, "combineLevelsMinutes", v.value(GroupSettingsSchema.COMBINE_LEVELS), 0);
		minutes(m, "groupPostsMinutes", v.value(GroupSettingsSchema.GROUP_POSTS), 0);
		flag(m, "screenshot", v.value(GroupSettingsSchema.SCREENSHOT));
		flag(m, "pickupShot", v.value(GroupSettingsSchema.PICKUP_SHOT));
		minutes(m, "pickupMinutes", v.value(GroupSettingsSchema.PICKUP_MINUTES), 1);
		pick(m, "graveScreenshot", v.value(GroupSettingsSchema.GRAVE_SHOT), GRAVE_SHOTS);
		flag(m, "repostBoard", v.value(GroupSettingsSchema.REPOST_BOARD));
		return m;
	}

	private static void minutes(Map<String, Object> m, String field, long value, long min)
	{
		if (value != GroupSettingsSchema.OWN)
		{
			m.put(field, Math.max(min, value));
		}
	}

	private static void flag(Map<String, Object> m, String field, long value)
	{
		if (value != GroupSettingsSchema.OWN)
		{
			m.put(field, value != 0);
		}
	}

	private static void pick(Map<String, Object> m, String field, long value, String[] names)
	{
		if (value != GroupSettingsSchema.OWN)
		{
			m.put(field, names[(int) Math.max(0, Math.min(names.length - 1, value))]);
		}
	}

	private static <E extends Enum<E>> List<Object> names(E[] all, Set<E> kept)
	{
		List<Object> out = new ArrayList<>();
		for (E e : all)
		{
			if (kept.contains(e))
			{
				out.add(e.name());
			}
		}
		return out;
	}

	/** The leader's shared webhooks, or null when the leader shares none. A member's own still wins in Runner. */
	private static Map<String, Object> shared(GroupWebhooks w)
	{
		if (w == null || !w.shared)
		{
			return null;
		}
		Map<String, Object> channels = new LinkedHashMap<>();
		for (Webhook hook : Webhook.values())
		{
			Webhooks.Setting s = w.settings.get(hook);
			if (s != null)
			{
				channels.put(hook.name(), map("url", s.url, "poster", s.mode.name(), "name", s.name));
			}
		}
		return map("by", w.by, "channels", channels);
	}

	/** Take the next frame and hold it under {@code key}, for a later event's {@code screenshot}. */
	static Map<String, Object> capture(String key)
	{
		return envelope("key", key);
	}

	/** The frame held under {@code key} is no longer wanted. */
	static Map<String, Object> release(String key)
	{
		return capture(key);
	}

	/**
	 * Once per run after a {@link #READY}: what GIM kept for its own Discord posts before the split, so Discord
	 * Runner carries on editing the same messages. Each value is the file's text as GIM wrote it, or null.
	 */
	static Map<String, Object> legacy(String boards, String levelStreaks, String groupedPosts)
	{
		return Collections.unmodifiableMap(
			envelope("statusBoard", boards, "levelStreaks", levelStreaks, "groupedPosts", groupedPosts));
	}
}
