package com.vinnyvangogh.groupironman;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A first untradeable drop is both an untradeable unique and a new collection log slot, and the game tells us twice.
 * This keeps one line: the collection log slot wins and the unique's copy of that item is dropped, whichever arrives
 * first. A unique waits {@link #WINDOW_MS} for its slot message before it is released.
 */
final class LogDedupe
{
	static final long WINDOW_MS = 3000;

	private final List<Held> held = new ArrayList<>();
	private final Map<String, Long> slots = new HashMap<>();

	private static final class Held
	{
		GroupEvent event;
		final long due;

		Held(GroupEvent event, long due)
		{
			this.event = event;
			this.due = due;
		}
	}

	/** A unique to show. Items already logged are removed; the rest is held for {@link #due}. */
	void unique(GroupEvent event, ItemLookup lookup, long now)
	{
		slots.values().removeIf(at -> now - at > WINDOW_MS);
		GroupEvent rest = strip(event, lookup, now);
		if (rest != null)
		{
			held.add(new Held(rest, now + WINDOW_MS));
		}
	}

	/** A collection log slot named {@code item}: drops that item from any held unique. */
	void slot(String item, ItemLookup lookup, long now)
	{
		slots.put(item.toLowerCase(Locale.ROOT), now);
		for (Held h : new ArrayList<>(held))
		{
			h.event = strip(h.event, lookup, now);
			if (h.event == null)
			{
				held.remove(h);
			}
		}
	}

	/** Held uniques whose wait is over. */
	List<GroupEvent> due(long now)
	{
		List<GroupEvent> out = new ArrayList<>();
		held.removeIf(h ->
		{
			if (h.due > now)
			{
				return false;
			}
			out.add(h.event);
			return true;
		});
		return out;
	}

	private GroupEvent strip(GroupEvent event, ItemLookup lookup, long now)
	{
		Map<Integer, Integer> kept = new LinkedHashMap<>();
		for (Map.Entry<Integer, Integer> e : event.items.entrySet())
		{
			Long at = slots.get(String.valueOf(lookup.name(e.getKey())).toLowerCase(Locale.ROOT));
			if (at == null || now - at > WINDOW_MS)
			{
				kept.put(e.getKey(), e.getValue());
			}
		}
		return kept.isEmpty() ? null : kept.equals(event.items) ? event : event.toBuilder().items(kept).build();
	}
}
