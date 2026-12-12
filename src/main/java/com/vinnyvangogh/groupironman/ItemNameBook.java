package com.vinnyvangogh.groupironman;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntConsumer;

/**
 * Item names the panel reads. A name the cache has not got yet reads "item 1234" for that one draw, and the first
 * miss for an id asks {@code onMiss} to look it up, so the next draw has the real name. Without that ask, an id
 * nothing happened to resolve (a snapshot that arrived before the item list was loaded, say) showed "item 1234" in
 * the Banks and Group storage hovers for as long as the plugin ran. Each id is asked for once, so an id the game
 * has no name for cannot make the panel redraw forever.
 */
final class ItemNameBook
{
	private final Map<Integer, String> names;
	private final IntConsumer onMiss;
	private final Set<Integer> asked = ConcurrentHashMap.newKeySet();

	ItemNameBook(Map<Integer, String> names, IntConsumer onMiss)
	{
		this.names = names;
		this.onMiss = onMiss;
	}

	String name(int id)
	{
		String name = names.get(id);
		if (name != null)
		{
			return name;
		}
		if (asked.add(id))
		{
			onMiss.accept(id);
		}
		return "item " + id;
	}

	/** Forget which ids were asked for, when the names are cleared. */
	void reset()
	{
		asked.clear();
	}
}
