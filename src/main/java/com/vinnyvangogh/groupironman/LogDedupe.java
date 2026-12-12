package com.vinnyvangogh.groupironman;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** A first untradeable is a unique and a new log slot: keep the slot line, hold the unique {@link #WINDOW_MS}. */
final class LogDedupe
{
	static final long WINDOW_MS = 3000;

	private final Map<GroupEvent, Long> held = new LinkedHashMap<>();
	private final Map<String, Long> slots = new HashMap<>();

	void unique(GroupEvent event, ItemLookup lookup, long now)
	{
		held.put(event, now + WINDOW_MS);
		slot(null, lookup, now);
	}

	/** A slot line the player will see replaces the unique; one that is switched off must not swallow it. */
	void slot(String item, ItemLookup lookup, long now, boolean shown)
	{
		if (shown)
		{
			slot(item, lookup, now);
		}
	}

	void slot(String item, ItemLookup lookup, long now)
	{
		slots.values().removeIf(at -> now - at > WINDOW_MS);
		if (item != null)
		{
			slots.put(item.toLowerCase(Locale.ROOT), now);
		}
		Map<GroupEvent, Long> old = new LinkedHashMap<>(held);
		held.clear();
		old.forEach((e, due) ->
		{
			Map<Integer, Integer> kept = new TreeMap<>(e.items);
			kept.keySet().removeIf(id -> slots.containsKey(String.valueOf(lookup.name(id)).toLowerCase(Locale.ROOT)));
			if (!kept.isEmpty())
			{
				held.put(kept.size() == e.items.size() ? e : e.toBuilder().items(kept).build(), due);
			}
		});
	}

	List<GroupEvent> due(long now)
	{
		List<GroupEvent> out = new ArrayList<>();
		held.entrySet().removeIf(h -> h.getValue() <= now && out.add(h.getKey()));
		return out;
	}
}
