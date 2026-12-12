package com.vinnyvangogh.groupironman;

import com.vinnyvangogh.groupironman.GroupSearch.Source;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Everything the group panel shows beyond builds: each member's last bank,
 * what they carry, their live stats, and group storage.
 *
 * <p>Keyed by display name, not party member id. Ids are new every time a
 * member joins a party, and a bank seen yesterday should still be there
 * today: that is the point of "last seen".
 *
 * <p>Written from the party thread and read on the Swing thread, so every map
 * is concurrent and every read returns a copy.
 */
final class GroupRoster
{
	private static final class Storage
	{
		final long at;
		final String by;
		final Map<Integer, Integer> items;

		Storage(long at, String by, Map<Integer, Integer> items)
		{
			this.at = at;
			this.by = by;
			this.items = items;
		}
	}

	private final Map<String, BankSnapshot> banks = new ConcurrentHashMap<>();
	private final Map<String, GroupCodec.Carried> carried = new ConcurrentHashMap<>();
	private final Map<String, MemberStats> stats = new ConcurrentHashMap<>();
	private final Map<String, MemberExtras> extras = new ConcurrentHashMap<>();
	private final Map<String, Long> heard = new ConcurrentHashMap<>();
	private final Map<String, Long> onlineSince = new ConcurrentHashMap<>();
	private final Map<String, LastSeen> seen = new ConcurrentHashMap<>();
	private final Set<String> strangers = ConcurrentHashMap.newKeySet();
	private final StorageLog log = new StorageLog();
	private final DropLog events = new DropLog();
	/** Every event, for the Log tab: see {@link ActivityLog}. */
	private final DropLog feed = ActivityLog.newFeed();
	/** Hiscore levels for members who do not share stats. */
	private final HiscoreBook hiscores = new HiscoreBook();
	private volatile Storage storage;
	/** When this player was last seen logged in, by this client; 0 when never. */
	private volatile long lastPlayed;

	/** What each member is doing in an activity now ({@link ActivityState}), this player included. */
	private final Map<String, ActivityState> activities = new ConcurrentHashMap<>();
	/** A member's activity not heard of for this long is gone: their client sends one each minute while in it. */
	static final long ACTIVITY_STALE_MS = 5 * 60_000L;

	/** {@code member}'s activity now; {@link ActivityState#NONE} (or any inactive state) removes it. */
	void putActivity(String member, ActivityState state)
	{
		if (state == null || !state.active())
		{
			activities.remove(member);
		}
		else
		{
			activities.put(member, state);
		}
	}

	/**
	 * Activities still current at {@code now}: each heard of in the last {@link #ACTIVITY_STALE_MS}, by its own
	 * time or by when its member was last heard from. A client that crashed mid-run sends no clear, so it ages out.
	 */
	Map<String, ActivityState> activities(long now)
	{
		Map<String, ActivityState> out = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
		activities.forEach((member, s) ->
		{
			long last = Math.max(s.at, heard.getOrDefault(member, 0L));
			if (now - last <= ACTIVITY_STALE_MS)
			{
				out.put(member, s);
			}
		});
		return out;
	}

	/** Something arrived from {@code member} at {@code at}. Only ever moves forward. */
	void heard(String member, long at)
	{
		Long before = heard.get(member);
		if (before == null || !Presence.online(before, at))
		{
			onlineSince.put(member, at);
		}
		heard.merge(member, at, Math::max);
	}

	/** When {@code member} came online after a gap, by this client's clock; 0 when never heard. */
	long onlineSince(String member)
	{
		return onlineSince.getOrDefault(member, 0L);
	}

	Map<String, Long> lastHeard()
	{
		return new TreeMap<>(heard);
	}

	/** {@code member} was seen online ({@link LastSeen#merge}: only ever moves forward). */
	void seen(String member, LastSeen sighting)
	{
		seen.merge(member, sighting, LastSeen::merge);
	}

	/** When each member was last seen online, by this client or from the cache. */
	Map<String, LastSeen> lastSeen()
	{
		return new TreeMap<>(seen);
	}

	void markPlayed(long at)
	{
		lastPlayed = Math.max(lastPlayed, at);
	}

	long lastPlayed()
	{
		return lastPlayed;
	}

	/**
	 * Keeps the seed vault already known when the new one is unknown: a member
	 * who restarted and has not opened the vault since still has the same seeds.
	 */
	void putExtras(String member, MemberExtras incoming)
	{
		extras.merge(member, incoming, (old, now) ->
			now.seedVaultAt < 0 && old.seedVaultAt >= 0 ? now.withSeedVault(old.seedVault, old.seedVaultAt) : now);
	}

	Map<String, MemberExtras> extras()
	{
		return new TreeMap<>(extras);
	}

	void clearExtras()
	{
		extras.clear();
	}

	DropLog events()
	{
		return events;
	}

	HiscoreBook hiscores()
	{
		return hiscores;
	}

	/** Every group event, yours and members', newest first: the Log tab. */
	DropLog feed()
	{
		return feed;
	}

	/** How many members other than {@code self} were heard from recently. */
	int othersOnline(String self, long now)
	{
		int n = 0;
		for (Map.Entry<String, Long> e : heard.entrySet())
		{
			if (!e.getKey().equalsIgnoreCase(self) && Presence.online(e.getValue(), now))
			{
				n++;
			}
		}
		return n;
	}

	/** Positions of members heard from recently, for the world map. */
	Map<String, MemberStats> onlineStats(long now)
	{
		Map<String, MemberStats> out = new TreeMap<>();
		for (Map.Entry<String, MemberStats> e : stats.entrySet())
		{
			Long at = heard.get(e.getKey());
			if (at != null && Presence.online(at, now))
			{
				out.put(e.getKey(), e.getValue());
			}
		}
		return out;
	}

	/** Keeps the newer of the two, so a stale resend cannot replace a fresher bank. */
	boolean putBank(String member, BankSnapshot bank)
	{
		BankSnapshot old = banks.get(member);
		if (old != null && old.takenAt() >= bank.takenAt())
		{
			return false;
		}
		banks.put(member, bank);
		return true;
	}

	void putCarried(String member, GroupCodec.Carried items)
	{
		carried.put(member, items);
	}

	void putStats(String member, MemberStats s)
	{
		stats.put(member, s);
	}

	/** Every member's last stats, online or not. */
	Map<String, MemberStats> allStats()
	{
		return new TreeMap<>(stats);
	}

	/** Every member's last inventory and worn items, online or not. */
	Map<String, GroupCodec.Carried> allCarried()
	{
		return new TreeMap<>(carried);
	}

	/** A party member not on the in-game group roster sent something; it was dropped. */
	void stranger(String name)
	{
		strangers.add(name);
	}

	Set<String> strangers()
	{
		return new TreeSet<>(strangers);
	}

	void clearStrangers()
	{
		strangers.clear();
	}

	/** Records a storage visit in the log and, when it is the newest seen, as the current storage. */
	boolean putStorage(StorageChange change)
	{
		Storage s = storage;
		if (s == null || change.at() >= s.at)
		{
			storage = new Storage(change.at(), change.member(), change.after());
		}
		return log.add(change);
	}

	void clearLive()
	{
		clearCarried();
		clearStats();
	}

	void clearCarried()
	{
		carried.clear();
	}

	void clearStats()
	{
		stats.clear();
	}

	void clearAll()
	{
		clearLive();
		strangers.clear();
		banks.clear();
		log.clear();
		storage = null;
		extras.clear();
		heard.clear();
		onlineSince.clear();
		seen.clear();
		events.clear();
		feed.clear();
		hiscores.clear();
		lastPlayed = 0;
	}

	/**
	 * Removes everything filed under a member name {@code drop} accepts: their events, storage visits, banks and
	 * live data. Returns the names that had anything, for the one log line.
	 */
	Set<String> purge(Predicate<String> drop)
	{
		Set<String> hit = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
		events.entries().forEach(e -> { if (drop.test(e.member)) hit.add(e.member); });
		feed.entries().forEach(e -> { if (drop.test(e.member)) hit.add(e.member); });
		log.entries().forEach(c -> { if (drop.test(c.member())) hit.add(c.member()); });
		for (Map<String, ?> m : Arrays.asList(banks, carried, stats, extras, heard, onlineSince, seen, activities))
		{
			m.keySet().removeIf(n -> drop.test(n) && (hit.add(n) || true));
		}
		events.removeMembers(drop);
		feed.removeMembers(drop);
		log.removeMembers(drop);
		return hit;
	}

	Map<String, BankSnapshot> banks()
	{
		return new TreeMap<>(banks);
	}

	StorageLog log()
	{
		return log;
	}

	/** Current group storage contents, empty when never seen. */
	Map<Integer, Integer> storageItems()
	{
		Storage s = storage;
		return s == null ? Collections.emptyMap() : s.items;
	}

	long storageAt()
	{
		Storage s = storage;
		return s == null ? -1 : s.at;
	}

	void restoreStorage(long at, String by, Map<Integer, Integer> items)
	{
		storage = new Storage(at, by, ItemCounts.sorted(items));
	}

	String storageBy()
	{
		Storage s = storage;
		return s == null ? "" : s.by;
	}

	boolean hasAnything()
	{
		return !banks.isEmpty() || !carried.isEmpty() || !stats.isEmpty() || storage != null || !extras.isEmpty()
			|| !events.entries().isEmpty() || !feed.entries().isEmpty();
	}

	/** Everything "who has it?" searches. */
	List<Source> searchSources()
	{
		List<Source> out = new ArrayList<>();
		for (Map.Entry<String, BankSnapshot> e : banks().entrySet())
		{
			out.add(new Source(e.getKey(), "bank", e.getValue().items(), e.getValue().takenAt()));
		}
		for (Map.Entry<String, GroupCodec.Carried> e : new TreeMap<>(carried).entrySet())
		{
			out.add(new Source(e.getKey(), "inventory", e.getValue().inventory, -1));
			// Reads "GroupShip equipped 1" in ::find and the Find tab (Board 2026-11-04).
			out.add(new Source(e.getKey(), "equipped", e.getValue().worn, -1));
			// "Yew logs: Alex log basket 14" (Board 2026-11-14), only where every item inside is known.
			for (Map.Entry<SkillingContainer, GroupCodec.Held> held : e.getValue().contents.entrySet())
			{
				out.add(new Source(e.getKey(), held.getKey().label.toLowerCase(Locale.ROOT),
					held.getValue().items, -1));
			}
		}
		for (Map.Entry<String, MemberExtras> e : extras().entrySet())
		{
			out.add(new Source(e.getKey(), "rune pouch", e.getValue().runePouch, -1));
			out.add(new Source(e.getKey(), "quiver", e.getValue().quiver, -1));
			if (e.getValue().seedVaultAt >= 0)
			{
				out.add(new Source(e.getKey(), "seed vault", e.getValue().seedVault,
					e.getValue().seedVaultAt));
			}
		}
		Storage s = storage;
		if (s != null)
		{
			out.add(new Source("Group", "storage", s.items, s.at));
		}
		return out;
	}

	/** Every item id the panel may need a name for. */
	List<Integer> knownItemIds()
	{
		List<Integer> out = new ArrayList<>();
		for (Source s : searchSources())
		{
			out.addAll(s.items.keySet());
		}
		for (StorageChange c : log.entries())
		{
			out.addAll(c.took().keySet());
			out.addAll(c.deposited().keySet());
		}
		for (GroupEvent e : events.entries())
		{
			out.addAll(e.items.keySet());
		}
		for (GroupEvent e : feed.entries())
		{
			out.addAll(e.items.keySet());
			out.addAll(e.taken.keySet());
		}
		return out;
	}
}
