package com.vinnyvangogh.groupironman;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** A first untradeable is a unique and a new log slot: keep the slot line, hold the unique {@link #WINDOW_MS}. */
final class LogDedupe
{
	static final long WINDOW_MS = 3000;

	private final List<Object[]> held = new ArrayList<>();
	private final Map<String, Long> slots = new HashMap<>();

	void unique(GroupEvent event, ItemLookup lookup, long now)
	{
		slots.values().removeIf(at -> now - at > WINDOW_MS);
		GroupEvent rest = strip(event, lookup, now);
		if (rest != null)
		{
			held.add(new Object[] {rest, now + WINDOW_MS});
		}
	}

	void slot(String item, ItemLookup lookup, long now)
	{
		slots.put(item.toLowerCase(Locale.ROOT), now);
		for (Object[] h : new ArrayList<>(held))
		{
			h[0] = strip((GroupEvent) h[0], lookup, now);
			if (h[0] == null)
			{
				held.remove(h);
			}
		}
	}

	List<GroupEvent> due(long now)
	{
		List<GroupEvent> out = new ArrayList<>();
		held.removeIf(h -> (long) h[1] <= now && out.add((GroupEvent) h[0]));
		return out;
	}

	private GroupEvent strip(GroupEvent event, ItemLookup lookup, long now)
	{
		Map<Integer, Integer> kept = new LinkedHashMap<>();
		event.items.forEach((id, n) ->
		{
			Long at = slots.get(String.valueOf(lookup.name(id)).toLowerCase(Locale.ROOT));
			if (at == null || now - at > WINDOW_MS)
			{
				kept.put(id, n);
			}
		});
		return kept.isEmpty() ? null : kept.equals(event.items) ? event : event.toBuilder().items(kept).build();
	}
}
