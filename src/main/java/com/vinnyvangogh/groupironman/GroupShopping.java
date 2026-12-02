package com.vinnyvangogh.groupironman;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.runelite.client.events.PluginMessage;

/**
 * GIM's side of the Group Shopping contract, v2: Group Shopping owns the lists, the requests, their storage and their
 * party sync; GIM only calls it. The Shopping tab opens its panel, the Gear tab adds to its lists and asks it for
 * requests, and GIM turns this player's own request events into group events. No reflection, no shared classes.
 *
 * <p>Version 1 of the namespace was a bridge in which GIM kept the lists. GIM still answers that bridge once, so the
 * lists it holds reach Group Shopping ({@link #LEGACY_READY}, {@link #restore}); after Group Shopping's v1
 * {@code bye} the import is done and GIM keeps nothing.
 *
 * <p>The builders are pure and static, so {@code GroupShoppingContractTest} checks each message against the shared
 * fixtures. Any thread: the bus posts synchronously on the caller's thread, and every map sent is a fresh copy.
 */
final class GroupShopping
{
	static final String NAMESPACE = "group-shopping";
	static final int VERSION = 2;
	static final String SOURCE = "gim-utilities";
	/** What Group Shopping puts in {@code source} on the messages it sends. */
	static final String COMPANION = "group-shopping";
	/** The one card the Shopping tab shows while no {@code started} has been heard. */
	static final String INSTALL_HINT = "Install Group Shopping for shared shopping lists";
	/** The list the Gear tab's "Add to shopping" puts items on. */
	static final String GEAR_LIST = "Shopping";
	/** Longest {@code ref} Group Shopping echoes. */
	static final int MAX_REF = 64;

	// GIM to Group Shopping (v2).
	static final String HELLO = "hello";
	static final String OPEN = "open";
	static final String CREATE_LIST = "createList";
	static final String ADD_ITEMS = "addItems";
	static final String REQUEST = "request";
	// Group Shopping to everyone (v2).
	static final String STARTED = "started";
	static final String STOPPING = "stopping";
	static final String REQUEST_MADE = "requestMade";
	static final String REQUEST_CLAIMED = "requestClaimed";
	static final String REQUEST_DONE = "requestDone";
	static final String LIST_CHANGED = "listChanged";
	// The v1 bridge, spoken only for the one-time import.
	static final int LEGACY_VERSION = 1;
	static final String LEGACY_HELLO = "hello";
	static final String LEGACY_READY = "ready";
	static final String LEGACY_RESTORE = "restore";
	static final String LEGACY_BYE = "bye";

	/** What GIM does with one message from Group Shopping. */
	enum Inbound
	{
		IGNORE, STARTED, STOPPING, IMPORT_DUE, IMPORT_DONE, REQUEST_EVENT, LIST_CHANGED
	}

	/** One active list as Group Shopping last announced it; shown read-only on the Group page. */
	static final class ListInfo
	{
		final String name;
		final int items;

		ListInfo(String name, int items)
		{
			this.name = name;
			this.items = items;
		}
	}

	private final Consumer<Object> bus;
	private final Map<String, ListInfo> lists = new java.util.concurrent.ConcurrentHashMap<>();
	private volatile boolean installed;
	private volatile String version = "";

	GroupShopping(Consumer<Object> bus)
	{
		this.bus = bus;
	}

	/** Group Shopping has said {@code started} and has not said {@code stopping}. */
	boolean installed()
	{
		return installed;
	}

	String version()
	{
		return version;
	}

	/** The lists Group Shopping has announced and not removed, by name. Empty until it says so. */
	java.util.List<ListInfo> lists()
	{
		java.util.List<ListInfo> out = new java.util.ArrayList<>(lists.values());
		out.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
		return out;
	}

	void send(String name, Map<String, Object> data)
	{
		bus.accept(new PluginMessage(NAMESPACE, name, data));
	}

	/** Sorts one message from Group Shopping. Anything not its own, ours included, is {@link Inbound#IGNORE}. */
	Inbound receive(PluginMessage m)
	{
		Map<String, Object> data = m.getData();
		if (!NAMESPACE.equals(m.getNamespace()) || data == null || !COMPANION.equals(data.get("source")))
		{
			return Inbound.IGNORE;
		}
		boolean legacy = data.get("v") instanceof Number && ((Number) data.get("v")).intValue() == LEGACY_VERSION;
		switch (m.getName())
		{
			case STARTED:
				installed = true;
				version = String.valueOf(data.getOrDefault("version", ""));
				return Inbound.STARTED;
			case STOPPING:
				installed = false;
				lists.clear();
				return Inbound.STOPPING;
			case LIST_CHANGED:
				return listChanged(data);
			case LEGACY_READY:
				return legacy ? Inbound.IMPORT_DUE : Inbound.IGNORE;
			case LEGACY_BYE:
				return legacy ? Inbound.IMPORT_DONE : Inbound.IGNORE;
			case REQUEST_MADE:
			case REQUEST_CLAIMED:
			case REQUEST_DONE:
				return Inbound.REQUEST_EVENT;
			default:
				return Inbound.IGNORE;
		}
	}

	private Inbound listChanged(Map<String, Object> data)
	{
		Object id = data.get("listId");
		if (!(id instanceof String) || ((String) id).isEmpty())
		{
			return Inbound.IGNORE;
		}
		if (Boolean.TRUE.equals(data.get("removed")))
		{
			lists.remove(id);
		}
		else
		{
			Object items = data.get("items");
			lists.put((String) id, new ListInfo(string(data.get("name"), 80), items instanceof Map ? ((Map<?, ?>) items).size() : 0));
		}
		return Inbound.LIST_CHANGED;
	}

	/**
	 * A request event of this player's own ({@code own} true, from {@code requestMade}, {@code requestClaimed} or
	 * {@code requestDone}) as the group event {@link RequestBoard} words; null when it is someone else's, so Group
	 * Shopping can never speak for another member (it writes its own chat line for theirs).
	 */
	static GroupEvent event(String name, Map<String, Object> data, String self, long now)
	{
		long kind;
		switch (name)
		{
			case REQUEST_MADE:
				kind = RequestBoard.KIND_MADE;
				break;
			case REQUEST_CLAIMED:
				kind = RequestBoard.KIND_CLAIMED;
				break;
			case REQUEST_DONE:
				kind = RequestBoard.KIND_DONE;
				break;
			default:
				return null;
		}
		Object member = data.get("member");
		if (!Boolean.TRUE.equals(data.get("own")) || !(member instanceof String) || self.isEmpty()
			|| !GroupMembers.key((String) member).equals(GroupMembers.key(self)))
		{
			return null;
		}
		GroupEvent.Builder b = GroupEvent.of(GroupEvent.Type.REQUEST, now, self)
			.text(string(data.get("name"), 80)).detail(string(data.get("detail"), 200)).number(kind);
		Object item = data.get("itemId");
		if (item instanceof Number && ((Number) item).intValue() > 0)
		{
			b.items(Collections.singletonMap(((Number) item).intValue(), 1));
		}
		return b.build();
	}

	private static String string(Object o, int max)
	{
		String s = o instanceof String ? (String) o : "";
		return s.length() > max ? s.substring(0, max) : s;
	}

	private static Map<String, Object> envelope(String ref)
	{
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("v", VERSION);
		m.put("source", SOURCE);
		if (ref != null && !ref.isEmpty())
		{
			m.put("ref", ref.length() > MAX_REF ? ref.substring(0, MAX_REF) : ref);
		}
		return m;
	}

	/** Asks whether Group Shopping is running; it answers {@code started}. */
	static Map<String, Object> hello()
	{
		return envelope(null);
	}

	/** Ask Group Shopping to show its side panel. */
	static Map<String, Object> open()
	{
		return envelope(null);
	}

	/** A new list: {@code solo} is this player's alone, else shared with {@code members} (null: the whole party). */
	static Map<String, Object> createList(String ref, String name, boolean solo, java.util.List<String> members,
		Map<Integer, Integer> items)
	{
		Map<String, Object> m = envelope(ref);
		m.put("name", name);
		m.put("solo", solo);
		if (members != null)
		{
			m.put("members", new java.util.ArrayList<>(members));
		}
		m.put("items", itemsOf(items));
		return m;
	}

	/** Items onto the live solo list called {@code name}, made when there is none. */
	static Map<String, Object> addItems(String ref, String name, Map<Integer, Integer> items)
	{
		Map<String, Object> m = envelope(ref);
		m.put("name", name);
		m.put("items", itemsOf(items));
		return m;
	}

	/** A request of this player's own for the party to fill; a blank {@code name} is left out for Group Shopping's. */
	static Map<String, Object> request(String ref, String name, Map<Integer, Integer> items)
	{
		Map<String, Object> m = envelope(ref);
		if (name != null && !name.trim().isEmpty())
		{
			m.put("name", name);
		}
		m.put("items", itemsOf(items));
		return m;
	}

	/** {@code {"<itemId>": qty}}, as the contract has it. */
	private static Map<String, Object> itemsOf(Map<Integer, Integer> items)
	{
		Map<String, Object> out = new LinkedHashMap<>();
		items.forEach((id, qty) -> out.put(String.valueOf(id), qty));
		return out;
	}

	/** The v1 hello: asks Group Shopping to run its one-time import of the lists GIM still holds. */
	static Map<String, Object> legacyHello(String version)
	{
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("v", LEGACY_VERSION);
		m.put("source", SOURCE);
		m.put("version", version);
		return m;
	}

	/** The v1 restore: the {@code shop} entry of GIM's old cache file as JSON text, or null when there was none. */
	static Map<String, Object> restore(String cache)
	{
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("v", LEGACY_VERSION);
		m.put("source", SOURCE);
		m.put("cache", cache);
		return m;
	}
}
