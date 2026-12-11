package com.vinnyvangogh.groupironman;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.IntPredicate;

/**
 * Turns what the game already told this client into events: a group storage
 * visit into its storage events, a drop's untradeables into a unique, a
 * storage minimum into its event. Pure; the client reads live in
 * {@link GroupEventEngine}.
 */
final class EventDetect
{
	/**
	 * Untradeables that drop all the time and are not what anyone means by a unique: clue and scroll box
	 * junk and the looting bag. Keys, totems and shards (Brimstone, Larran's, Mossy, Giant and Ecumenical
	 * keys, Ancient shards, Dark totems) are deliberately left out so they are announced.
	 */
	static final String DEFAULT_UNTRADEABLE_IGNORE = "Clue scroll, Clue geode, Clue bottle, Clue nest,"
		+ " Scroll box, Challenge scroll, Looting bag";

	/** The account type varbit's value for a Hardcore Group Ironman (Varbits.ACCOUNT_TYPE javadoc, runelite-api). */
	static final int HARDCORE_GROUP_IRONMAN = 5;

	private EventDetect()
	{
	}

	/** A member's storage visit as events: deposit, withdrawal, summary and "took the last". Thresholds come later. */
	static List<GroupEvent> storage(StorageChange change, ItemLookup lookup)
	{
		List<GroupEvent> out = new ArrayList<>();
		if (change == null || change.isEmpty())
		{
			return out;
		}
		String by = change.member();
		long at = change.at();
		if (!change.deposited().isEmpty())
		{
			out.add(GroupEvent.of(GroupEvent.Type.STORAGE_DEPOSIT, at, by).items(change.deposited())
				.number(EventText.value(change.deposited(), lookup)).build());
		}
		if (!change.took().isEmpty())
		{
			out.add(GroupEvent.of(GroupEvent.Type.STORAGE_WITHDRAWAL, at, by).items(change.took())
				.number(EventText.value(change.took(), lookup)).build());
		}
		out.add(GroupEvent.of(GroupEvent.Type.STORAGE_SUMMARY, at, by).items(change.deposited())
			.taken(change.took()).build());
		Map<Integer, Integer> last = new TreeMap<>();
		for (Map.Entry<Integer, Integer> e : change.took().entrySet())
		{
			if (change.after().getOrDefault(e.getKey(), 0) <= 0)
			{
				last.put(e.getKey(), e.getValue());
			}
		}
		if (!last.isEmpty())
		{
			out.add(GroupEvent.of(GroupEvent.Type.STORAGE_LAST, at, by).items(last).build());
		}
		return out;
	}

	static GroupEvent minimum(long at, String member, LowStock.Alert alert)
	{
		return GroupEvent.of(GroupEvent.Type.STORAGE_MINIMUM, at, member).text(alert.item).number(alert.have)
			.detail("minimum " + Amounts.GAME.of(alert.minimum)).build();
	}

	/** The untradeable items in a drop, less the ignored names; empty when there are none. */
	static Map<Integer, Integer> uniques(Map<Integer, Integer> drop, IntPredicate tradeable, ItemLookup lookup,
		String ignore)
	{
		Map<Integer, Integer> out = new TreeMap<>();
		for (Map.Entry<Integer, Integer> e : drop.entrySet())
		{
			if (!tradeable.test(e.getKey()) && !ignoredByList(lookup.name(e.getKey()), ignore))
			{
				out.put(e.getKey(), e.getValue());
			}
		}
		return out;
	}

	/** Whether the name is on the comma list: anywhere in the name, any case, '*' matches any run. */
	static boolean ignoredByList(String name, String ignore)
	{
		String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
		for (String entry : (ignore == null ? "" : ignore).toLowerCase(Locale.ROOT).split(","))
		{
			int at = 0;
			boolean hit = !entry.trim().isEmpty();
			for (String part : entry.trim().split("\\*"))
			{
				at = part.isEmpty() ? at : lower.indexOf(part, at);
				if (at < 0)
				{
					hit = false;
					break;
				}
				at += part.length();
			}
			if (hit)
			{
				return true;
			}
		}
		return false;
	}
}
