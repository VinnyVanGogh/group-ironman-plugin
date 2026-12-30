package com.vinnyvangogh.groupironman;

import com.google.gson.*;
import java.util.*;
import java.util.function.*;

/**
 * What survives a restart: members' last banks, the storage log, the last
 * group storage contents, members' rune pouch, quiver and seed vault, the
 * drops log, the Log tab's feed of every event ({@code feed}), when each member was last heard from and last seen
 * online ({@code seen}, for the live board) and when this player last
 * played, as one JSON document. Each member's last stats (world, place, HP,
 * prayer, run, levels) and carried items are kept too, so an offline member's
 * card shows where they were and what they had the last time you were both
 * online. Hiscore levels for members who do not share stats ({@link HiscoreBook}) are kept with when they were
 * read, so they show across restarts too.
 *
 * <p>Pure, {@code String} in and out. The plugin reads and writes the file
 * ({@code .runelite/gim-utilities/group-cache.json}) off the client thread. A
 * file this build cannot read is treated as empty, never as an error: losing
 * a cache costs one bank visit per member.
 */
final class GroupCache
{
	static final int VERSION = 1;
	static final int MAX_MEMBERS = 50;
	/** A world number past this in the file is not a world: read as unknown. */
	private static final int MAX_WORLD = 65535;

	private GroupCache()
	{
	}

	/** One storage log entry. */
	private static JsonObject logEntry(StorageChange c)
	{
		JsonObject entry = new JsonObject();
		entry.addProperty("ts", c.at());
		entry.addProperty("by", c.member());
		entry.add("took", ItemCounts.toJson(c.took()));
		entry.add("dep", ItemCounts.toJson(c.deposited()));
		if (!c.shared())
		{
			// Only written when set, so a file without it reads as shared, as every visit was before.
			entry.addProperty("ns", true);
		}
		return entry;
	}

	/**
	 * With {@code shop}, Shopping Run's saved state, kept unread ({@link ShoppingRun}); null for none. A build
	 * from before the Shopping tab ignores the key.
	 */
	static String write(Gson gson, GroupRoster roster, String webhooks, JsonObject shop)
	{
		JsonObject out = json(gson, roster);
		if (webhooks != null)
		{
			out.addProperty("gweb", webhooks);
		}
		if (shop != null)
		{
			out.add("shop", shop);
		}
		return gson.toJson(out);
	}

	/** The {@code shop} entry {@link #write} kept, or null when there is none or the text is unreadable. */
	static JsonElement shop(Gson gson, String json)
	{
		JsonObject root = root(gson, json);
		return root == null ? null : root.get("shop");
	}

	/** The document's JSON object; null for no text, unreadable text or anything but an object. */
	private static JsonObject root(Gson gson, String json)
	{
		return GroupCodec.object(gson, json, Integer.MAX_VALUE);
	}

	private static JsonObject json(Gson gson, GroupRoster roster)
	{
		JsonObject out = new JsonObject();
		out.addProperty("v", VERSION);

		out.add("banks", byMember(roster.banks(), b ->
		{
			JsonObject bank = new JsonObject();
			bank.addProperty("ts", b.takenAt());
			bank.add("i", ItemCounts.toJson(b.items()));
			return bank;
		}));

		JsonArray log = new JsonArray();
		for (StorageChange c : roster.log().entries())
		{
			log.add(logEntry(c));
		}
		out.add("log", log);

		if (roster.storageAt() >= 0)
		{
			JsonObject storage = new JsonObject();
			storage.addProperty("ts", roster.storageAt());
			storage.addProperty("by", roster.storageBy());
			storage.add("i", ItemCounts.toJson(roster.storageItems()));
			out.add("storage", storage);
		}

		out.add("extras", byMember(roster.extras(), GroupCodec::extrasJson));
		out.add("events", eventsJson(roster.events()));
		out.add("feed", eventsJson(roster.feed()));
		out.add("heard", byMember(roster.lastHeard(), JsonPrimitive::new));
		// When each member was last seen online ({@link LastSeen}): ts, w the world, p plugin.
		out.add("seen", byMember(roster.lastSeen(), s ->
		{
			JsonObject seen = new JsonObject();
			seen.addProperty("ts", s.at);
			seen.addProperty("w", s.world);
			seen.addProperty("p", s.plugin);
			return seen;
		}));
		out.addProperty("played", roster.lastPlayed());

		// Round 2: the last stats and carried items per member, for offline cards. Stored as
		// the party payload itself so the one decoder (and its limits) reads both.
		out.add("stats", byMember(roster.allStats(), s -> new JsonPrimitive(GroupCodec.encodeStats(gson, s))));
		// The whole payload, slots included: counts alone drew a noted stack unnoted until the member
		// resent (Board 2026-11-14). A build from before slots ignores the extra fields.
		out.add("carried", byMember(roster.allCarried(), c -> new JsonPrimitive(GroupCodec.encodeCarried(gson, c))));
		// Each member's last hiscore lookup: {"name": {"ts": 1700000000000, "l": {"Attack": 99}}}.
		out.add("hiscores", byMember(roster.hiscores().all(), h ->
		{
			JsonObject entry = new JsonObject();
			entry.addProperty("ts", h.at);
			JsonObject levels = new JsonObject();
			h.levels.forEach(levels::addProperty);
			entry.add("l", levels);
			JsonObject scores = new JsonObject();
			if (h.scores != null)
			{
				h.scores.forEach(scores::addProperty);
				entry.add("s", scores);
			}
			return entry;
		}));
		return out;
	}

	/** {@code {"name": entry, ...}} in the map's order. */
	private static <T> JsonObject byMember(Map<String, T> members, Function<T, JsonElement> entry)
	{
		JsonObject out = new JsonObject();
		members.forEach((name, value) -> out.add(name, entry.apply(value)));
		return out;
	}

	/**
	 * Each of the first {@link #MAX_MEMBERS} entries of a by-member object; nothing when {@code in} is not one (a
	 * file from before that key). An entry that is not readable still counts toward the limit.
	 */
	private static void eachMember(JsonElement in, BiConsumer<String, JsonElement> read)
	{
		int[] n = {0};
		GroupCodec.eachEntry(in, (name, value) ->
		{
			if (n[0]++ < MAX_MEMBERS)
			{
				read.accept(name, value);
			}
		});
	}

	/** {@link #eachMember}, for the entries that are objects. */
	private static void eachMemberObject(JsonElement in, BiConsumer<String, JsonObject> read)
	{
		eachMember(in, (name, value) ->
		{
			if (value.isJsonObject())
			{
				read.accept(name, value.getAsJsonObject());
			}
		});
	}

	/** Each object in the array {@code in}; nothing when it is not an array. */
	private static void eachObject(JsonElement in, Consumer<JsonObject> read)
	{
		if (in == null || !in.isJsonArray())
		{
			return;
		}
		for (JsonElement item : in.getAsJsonArray())
		{
			if (item.isJsonObject())
			{
				read.accept(item.getAsJsonObject());
			}
		}
	}

	/** {@code by}, the member an entry is filed under; null when missing. */
	private static String by(JsonObject entry)
	{
		JsonElement by = entry.get("by");
		return by == null || !by.isJsonPrimitive() ? null : by.getAsString();
	}

	/** The numbers in {@code l}; {@link HiscoreBook#restore} drops the ones out of range. */
	private static Map<String, Integer> levelsFrom(JsonElement l)
	{
		Map<String, Integer> levels = new LinkedHashMap<>();
		GroupCodec.eachEntry(l, (name, value) ->
			levels.put(name, GroupCodec.clamp(GroupCodec.longOr(value, 0), 0, Integer.MAX_VALUE)));
		return levels;
	}

	/**
	 * A list of events as the party sends them ({@link GroupCodec#eventJson}),
	 * plus {@code by} and, for a storage summary, {@code tk} its withdrawals.
	 */
	private static JsonArray eventsJson(DropLog events)
	{
		JsonArray out = new JsonArray();
		for (GroupEvent e : events.entries())
		{
			JsonObject entry = GroupCodec.eventJson(e);
			entry.addProperty("by", e.member);
			if (!e.taken.isEmpty())
			{
				entry.add("tk", ItemCounts.toJson(e.taken));
			}
			out.add(entry);
		}
		return out;
	}

	private static boolean isTrue(JsonElement p)
	{
		return p != null && p.isJsonPrimitive() && p.getAsJsonPrimitive().isBoolean() && p.getAsBoolean();
	}

	/** Files the events in the array {@code in} that {@code keep} takes; the unreadable ones are left out. */
	private static void readEvents(JsonElement in, DropLog into, Predicate<GroupEvent> keep)
	{
		eachObject(in, entry ->
		{
			String by = by(entry);
			GroupEvent event = by == null ? null : GroupCodec.eventFrom(entry, by);
			if (event != null && keep.test(event))
			{
				into.add(event.toBuilder().taken(ItemCounts.fromJson(entry.get("tk"), GroupCodec.MAX_STORAGE_ITEMS))
					.build());
			}
		});
	}

	/** A feed from an older file's drops log and storage log, already read into {@code roster}. */
	private static void seedFeed(GroupRoster roster)
	{
		for (GroupEvent e : roster.events().entries())
		{
			roster.feed().add(e);
		}
		for (StorageChange c : roster.log().entries())
		{
			roster.feed().add(GroupEvent.of(GroupEvent.Type.STORAGE_SUMMARY, c.at(), c.member())
				.items(c.deposited()).taken(c.took()).build());
		}
	}

	private static void readPayloads(Gson gson, JsonElement in, GroupRoster roster)
	{
		eachMember(in, (name, value) ->
		{
			GroupCodec.Decoded d = value.isJsonPrimitive() ? GroupCodec.decode(gson, value.getAsString()) : null;
			if (d != null && d.kind == GroupCodec.Kind.STATS)
			{
				roster.putStats(name, d.stats);
			}
			else if (d != null && d.kind == GroupCodec.Kind.CARRIED)
			{
				roster.putCarried(name, d.carried);
			}
		});
	}

	/** The webhooks document {@link #write(Gson, GroupRoster, String)} kept, or null; its signature is checked later. */
	static String webhooks(Gson gson, String json)
	{
		JsonObject root = root(gson, json);
		JsonElement w = root == null ? null : root.get("gweb");
		return w != null && w.isJsonPrimitive() ? w.getAsString() : null;
	}

	/** Loads into {@code roster}. Returns false, leaving it untouched, when the text is unreadable. */
	static boolean read(Gson gson, String json, GroupRoster roster)
	{
		JsonObject in = root(gson, json);
		Long v = in == null ? null : ItemCounts.longValue(in.get("v"));
		if (v == null || v < 1)
		{
			return false;
		}

		eachMemberObject(in.get("banks"), (name, bank) ->
		{
			Long ts = ItemCounts.longValue(bank.get("ts"));
			if (ts != null)
			{
				roster.putBank(name, new BankSnapshot(ts, ItemCounts.fromJson(bank.get("i"), GroupCodec.MAX_BANK_ITEMS)));
			}
		});

		eachObject(in.get("log"), entry ->
		{
			Long ts = ItemCounts.longValue(entry.get("ts"));
			String by = by(entry);
			if (ts != null && by != null)
			{
				roster.log().add(new StorageChange(ts, by,
					ItemCounts.fromJson(entry.get("took"), GroupCodec.MAX_STORAGE_ITEMS),
					ItemCounts.fromJson(entry.get("dep"), GroupCodec.MAX_STORAGE_ITEMS),
					Collections.emptyMap(), !isTrue(entry.get("ns"))));
			}
		});

		JsonElement storage = in.get("storage");
		if (storage != null && storage.isJsonObject())
		{
			JsonObject s = storage.getAsJsonObject();
			Long ts = ItemCounts.longValue(s.get("ts"));
			String by = by(s);
			if (ts != null)
			{
				roster.restoreStorage(ts, by == null ? "" : by,
					ItemCounts.fromJson(s.get("i"), GroupCodec.MAX_STORAGE_ITEMS));
			}
		}

		// Part 3. A part 2 file has none of these keys and loads as before.
		eachMemberObject(in.get("extras"), (name, x) -> roster.putExtras(name, GroupCodec.extrasFrom(x)));

		readEvents(in.get("events"), roster.events(), e -> e.type.logged());

		// After "log" and "events": an older file's feed starts from them.
		JsonElement feed = in.get("feed");
		if (feed != null && feed.isJsonArray())
		{
			readEvents(feed, roster.feed(), e -> true);
		}
		else
		{
			seedFeed(roster);
		}

		eachMember(in.get("heard"), (name, value) ->
		{
			Long at = ItemCounts.longValue(value);
			if (at != null && at > 0)
			{
				roster.heard(name, at);
			}
		});

		// A file from before last-seen was kept has none, and loads as before.
		eachMemberObject(in.get("seen"), (name, value) ->
		{
			long at = GroupCodec.longOr(value.get("ts"), 0);
			if (at > 0)
			{
				long w = GroupCodec.longOr(value.get("w"), 0);
				roster.seen(name, new LastSeen(at, w < 0 || w > MAX_WORLD ? 0 : (int) w, isTrue(value.get("p"))));
			}
		});

		Long played = ItemCounts.longValue(in.get("played"));
		if (played != null && played > 0)
		{
			roster.markPlayed(played);
		}
		readPayloads(gson, in.get("stats"), roster);
		readPayloads(gson, in.get("carried"), roster);
		// A file from before hiscores has no key and loads as before.
		eachMemberObject(in.get("hiscores"), (name, entry) ->
			roster.hiscores().restore(name, GroupCodec.longOr(entry.get("ts"), 0), levelsFrom(entry.get("l")),
				entry.has("s") ? levelsFrom(entry.get("s")) : null));
		return true;
	}
}
