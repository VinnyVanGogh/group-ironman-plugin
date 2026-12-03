package com.vinnyvangogh.groupironman;

import java.util.EnumMap;
import java.util.Map;
import java.util.Map.Entry;

/**
 * The short form of an event for the on-screen Group box: an icon, the member, a few words and a short time,
 * instead of the full sentence the panel and Discord use ({@link EventText}). Pure, so every type at every size
 * is tested without a client. What fits and what is cut is {@link OverlayStyle.EventRow}'s business.
 */
final class BoxText
{
	/** The small built-in pictures, for events that have no skill or item to show. */
	enum Glyph
	{
		ONLINE, OFFLINE, DEATH, QUEST, DIARY, CLOG, PET, BEST, KILLS, COMBAT
	}

	/**
	 * One picture: a skill ({@link #skill}), an item ({@link #itemId}) or a {@link #glyph}. An item may also carry a
	 * glyph, drawn while the item's picture is not ready.
	 */
	static final class Icon
	{
		final String skill;
		final int itemId;
		final Glyph glyph;

		private Icon(String skill, int itemId, Glyph glyph)
		{
			this.skill = skill;
			this.itemId = itemId;
			this.glyph = glyph;
		}

		static Icon skill(String name)
		{
			return new Icon(name, -1, null);
		}

		static Icon item(int id)
		{
			return new Icon(null, id, null);
		}

		/** The item when its id is known, else the glyph alone. */
		static Icon item(int id, Glyph fallback)
		{
			return new Icon(null, id < 0 ? -1 : id, fallback);
		}

		static Icon glyph(Glyph glyph)
		{
			return new Icon(null, -1, glyph);
		}
	}

	/** One event line, split so the overlay can cut the detail and never the member or the time. */
	static final class Line
	{
		/** Null when icons are off or the event has none. */
		final Icon icon;
		final String member;
		final String detail;
		/** Empty when times are off. */
		final String ago;

		Line(Icon icon, String member, String detail, String ago)
		{
			this.icon = icon;
			this.member = member;
			this.detail = detail;
			this.ago = ago;
		}
	}

	/** What one type says: the picture, and the words with the picture and without it. */
	private static final class Part
	{
		final Icon icon;
		final String withIcon;
		final String textOnly;

		Part(Icon icon, String withIcon, String textOnly)
		{
			this.icon = icon;
			this.withIcon = withIcon;
			this.textOnly = textOnly;
		}
	}

	private interface Fmt
	{
		Part apply(GroupEvent e, ItemLookup lookup, int tier);
	}

	private static final Map<GroupEvent.Type, Fmt> FORMS = new EnumMap<>(GroupEvent.Type.class);

	static
	{
		FORMS.put(GroupEvent.Type.LEVEL_UP, BoxText::level);
		FORMS.put(GroupEvent.Type.MAXED, (e, l, t) -> "total".equalsIgnoreCase(e.text)
			? skill("Overall", "maxed", "maxed") : skill(e.text, "99", "99 " + e.text));
		FORMS.put(GroupEvent.Type.XP_MILESTONE, (e, l, t) -> skill(e.text, l.amount(e.number) + " xp",
			e.text + " " + l.amount(e.number) + " xp"));
		FORMS.put(GroupEvent.Type.TOTAL_LEVEL, (e, l, t) -> skill("Overall", Long.toString(e.number), "total " + e.number));
		FORMS.put(GroupEvent.Type.COMBAT_LEVEL, (e, l, t) -> glyph(Glyph.COMBAT, (t == 0 ? "cmb " : "combat ") + e.number));
		FORMS.put(GroupEvent.Type.QUEST, (e, l, t) -> glyph(Glyph.QUEST, e.text, "quest: " + e.text));
		FORMS.put(GroupEvent.Type.QUEST_POINTS, (e, l, t) -> glyph(Glyph.QUEST, e.number + " QP"));
		FORMS.put(GroupEvent.Type.DIARY, (e, l, t) -> glyph(Glyph.DIARY, e.text, "diary: " + e.text));
		FORMS.put(GroupEvent.Type.CLOG, (e, l, t) -> named(Glyph.CLOG, e, l, e.text, "log: " + e.text));
		FORMS.put(GroupEvent.Type.PERSONAL_BEST, (e, l, t) -> glyph(Glyph.BEST, e.text, "PB: " + e.text));
		FORMS.put(GroupEvent.Type.KC_MILESTONE, (e, l, t) -> glyph(Glyph.KILLS, e.number + " " + e.text));
		FORMS.put(GroupEvent.Type.PET, (e, l, t) -> named(Glyph.PET, e, l, t == 0 || e.text.isEmpty() ? "pet" : "pet " + e.text));
		FORMS.put(GroupEvent.Type.DEATH, (e, l, t) -> glyph(Glyph.DEATH,
			t == 2 && !e.location.isEmpty() ? "died " + e.location : "died"));
		FORMS.put(GroupEvent.Type.DEATH_VALUE, (e, l, t) -> glyph(Glyph.DEATH, "-" + l.amount(e.number),
			"lost " + l.amount(e.number)));
		FORMS.put(GroupEvent.Type.HC_LIFE_LOST, (e, l, t) -> glyph(Glyph.DEATH, "life lost"));
		FORMS.put(GroupEvent.Type.ONLINE, (e, l, t) -> "offline".equals(e.text)
			? glyph(Glyph.OFFLINE, "offline") : glyph(Glyph.ONLINE, t == 0 && e.world > 0 ? "W" + e.world : "online" + world(e), "online" + world(e)));
		FORMS.put(GroupEvent.Type.BACK, (e, l, t) -> glyph(Glyph.ONLINE, "back " + e.number + "d"));
		FORMS.put(GroupEvent.Type.SLAYER, (e, l, t) -> slayer(e));
		FORMS.put(GroupEvent.Type.DROP, BoxText::drop);
		FORMS.put(GroupEvent.Type.UNIQUE, BoxText::drop);
		FORMS.put(GroupEvent.Type.STORAGE_SUMMARY, BoxText::storage);
	}

	private BoxText()
	{
	}

	/** The event as a box line at this size; icons and times as the settings say. */
	static Line format(GroupEvent e, ItemLookup lookup, BoxSize size, boolean icons, BoxTimes times, long now)
	{
		if (!icons)
		{
			// No picture is drawn, so do not start a scan of the item list for one.
			lookup = withoutNameSearch(lookup);
		}
		Fmt form = FORMS.get(e.type);
		Part part = form == null ? new Part(null, EventText.describe(e, lookup), EventText.describe(e, lookup))
			: form.apply(e, lookup, size.tier);
		boolean pictured = icons && part.icon != null;
		return new Line(pictured ? part.icon : null, e.member, pictured ? part.withIcon : part.textOnly,
			times.of(now, e.at));
	}

	/** {@code lookup} with every answer but {@link ItemLookup#itemId}, which stays unknown. */
	private static ItemLookup withoutNameSearch(ItemLookup lookup)
	{
		return new ItemLookup()
		{
			@Override
			public String name(int id)
			{
				return lookup.name(id);
			}

			@Override
			public long price(int id)
			{
				return lookup.price(id);
			}

			@Override
			public int slot(int id)
			{
				return lookup.slot(id);
			}

			@Override
			public int combatStyles(int id)
			{
				return lookup.combatStyles(id);
			}

			@Override
			public long highAlch(int id)
			{
				return lookup.highAlch(id);
			}

			@Override
			public String amount(long amount)
			{
				return lookup.amount(amount);
			}
		};
	}

	/** The level before a level-up's first: what it knew, or one below. */
	private static long from(GroupEvent e)
	{
		return e.previous > 0 && e.previous < e.number ? e.previous : e.number - 1;
	}

	/**
	 * Consecutive level-ups of one skill by one member (newest first, as {@link ToastQueue#recent} gives them)
	 * become one event: the newest level, from the level before the oldest, at the newest time. Anything else,
	 * including a level-up with another event between, is kept as it is.
	 */
	static java.util.List<GroupEvent> stack(java.util.List<GroupEvent> newestFirst)
	{
		java.util.List<GroupEvent> out = new java.util.ArrayList<>();
		for (GroupEvent e : newestFirst)
		{
			GroupEvent last = out.isEmpty() ? null : out.get(out.size() - 1);
			if (last != null && e.type == GroupEvent.Type.LEVEL_UP && last.type == GroupEvent.Type.LEVEL_UP
				&& e.member.equals(last.member) && e.text.equals(last.text) && e.number <= from(last) + 1)
			{
				out.set(out.size() - 1, last.toBuilder().previous(Math.min(from(e), from(last))).build());
			}
			else if (e.type.category == GroupEvent.Category.STORAGE && e.type != GroupEvent.Type.STORAGE_MINIMUM)
			{
				mergeVisit(out, visit(e));
			}
			else
			{
				out.add(e);
			}
		}
		return out;
	}

	/** Storage events of one member this close in time are one visit (the detector stamps them all alike). */
	static final long VISIT_WINDOW_MS = 5_000;

	/** The newest {@code max} events: the box has room for few, and a merged visit counts once. */
	static java.util.List<GroupEvent> newest(java.util.List<GroupEvent> newestFirst, int max)
	{
		java.util.List<GroupEvent> all = stack(newestFirst);
		return all.size() <= max ? all : new java.util.ArrayList<>(all.subList(0, Math.max(0, max)));
	}

	/**
	 * Any storage event as a summary: withdrawals in {@link GroupEvent#taken}, a deposit in
	 * {@link GroupEvent#items}, and in {@link GroupEvent#number} how many items the visit emptied.
	 */
	private static GroupEvent visit(GroupEvent e)
	{
		GroupEvent.Builder b = GroupEvent.of(GroupEvent.Type.STORAGE_SUMMARY, e.at, e.member).world(e.world)
			.broadcast(e.broadcast);
		switch (e.type)
		{
			case STORAGE_DEPOSIT:
				return b.items(e.items).build();
			case STORAGE_WITHDRAWAL:
				return b.taken(e.items).build();
			case STORAGE_LAST:
				return b.number(e.items.size()).build();
			default:
				return b.items(e.items).taken(e.taken).build();
		}
	}

	private static void mergeVisit(java.util.List<GroupEvent> out, GroupEvent v)
	{
		for (int i = 0; i < out.size(); i++)
		{
			GroupEvent o = out.get(i);
			if (o.type == GroupEvent.Type.STORAGE_SUMMARY && o.member.equals(v.member)
				&& Math.abs(o.at - v.at) <= VISIT_WINDOW_MS)
			{
				// The same counts arrive as a withdrawal and again in the summary: take the larger, never the sum.
				out.set(i, GroupEvent.of(GroupEvent.Type.STORAGE_SUMMARY, Math.max(o.at, v.at), o.member)
					.items(larger(o.items, v.items)).taken(larger(o.taken, v.taken))
					.number(Math.max(o.number, v.number)).world(Math.max(o.world, v.world)).build());
				return;
			}
		}
		out.add(v);
	}

	private static java.util.Map<Integer, Integer> larger(java.util.Map<Integer, Integer> a,
		java.util.Map<Integer, Integer> b)
	{
		java.util.Map<Integer, Integer> m = new java.util.TreeMap<>(a);
		for (Entry<Integer, Integer> e : b.entrySet())
		{
			m.merge(e.getKey(), e.getValue(), Math::max);
		}
		return m;
	}

	/** "took 107 Diamond +9 more (389K gp), emptied 2, put in 1 Red bead": a visit on one line. */
	private static Part storage(GroupEvent e, ItemLookup lookup, int tier)
	{
		StringBuilder out = new StringBuilder();
		if (!e.taken.isEmpty())
		{
			out.append("took ").append(lead(e.taken, lookup));
			long value = EventText.value(e.taken, lookup);
			if (value > 0)
			{
				out.append(" (").append(lookup.amount(value)).append(" gp)");
			}
			if (e.number > 0)
			{
				out.append(", emptied ").append(e.number);
			}
		}
		if (!e.items.isEmpty() && tier > 0)
		{
			out.append(out.length() == 0 ? "put in " : ", put in ").append(lead(e.items, lookup));
		}
		if (out.length() == 0)
		{
			out.append(e.number > 0 ? "emptied " + e.number : "storage visit");
		}
		String text = out.toString();
		return new Part(null, text, text);
	}

	/** The most valuable item with its count, and how many others there are: "107 Diamond +9 more". */
	private static String lead(java.util.Map<Integer, Integer> counts, ItemLookup lookup)
	{
		int best = -1;
		long bestValue = -1;
		for (Entry<Integer, Integer> i : counts.entrySet())
		{
			long value = lookup.price(i.getKey()) * i.getValue();
			if (value > bestValue)
			{
				best = i.getKey();
				bestValue = value;
			}
		}
		String head = lookup.amount(counts.get(best)) + " " + lookup.name(best);
		return counts.size() > 1 ? head + " +" + (counts.size() - 1) + " more" : head;
	}

	/** "Thieving 44": one level; "44 to 46" (compact: "+2") for a stack. */
	private static Part level(GroupEvent e, ItemLookup lookup, int tier)
	{
		long gained = e.number - from(e);
		if (gained <= 1)
		{
			return skill(e.text, Long.toString(e.number), e.text + " " + e.number);
		}
		// "to", not an arrow: the RuneScape font the banner is drawn in has no glyph for one and shows a box.
		String span = (from(e) + 1) + " to " + e.number;
		String plus = "+" + gained;
		return skill(e.text, tier == 0 ? plus : span, e.text + " " + (tier == 0 ? plus : span));
	}

	private static Part skill(String name, String withIcon, String textOnly)
	{
		return new Part(Icon.skill(name), withIcon, textOnly);
	}

	private static Part glyph(Glyph glyph, String text)
	{
		return new Part(Icon.glyph(glyph), text, text);
	}

	private static Part glyph(Glyph glyph, String withIcon, String textOnly)
	{
		return new Part(Icon.glyph(glyph), withIcon, textOnly);
	}

	private static Part named(Glyph glyph, GroupEvent e, ItemLookup lookup, String text)
	{
		return named(glyph, e, lookup, text, text);
	}

	/**
	 * A collection log slot or a pet: the item's own picture (its id carried on the event, or found by the name the
	 * game's line gave), the glyph until then.
	 */
	private static Part named(Glyph glyph, GroupEvent e, ItemLookup lookup, String withIcon, String textOnly)
	{
		int id = e.items.isEmpty() ? lookup.itemId(e.text) : e.items.keySet().iterator().next();
		return new Part(Icon.item(id, glyph), withIcon, textOnly);
	}

	private static String world(GroupEvent e)
	{
		return e.world > 0 ? " W" + e.world : "";
	}

	/** "19 Icefiends" for a new task, "done Icefiends" for a finished one; an older client's wording as it came. */
	private static Part slayer(GroupEvent e)
	{
		String what = e.number > 0 ? e.number + " " + e.text : "done " + e.text;
		return skill("Slayer", what, "Slayer " + what);
	}

	/** The item that is worth the most, so a drop's picture is the part that mattered; null when it has none. */
	private static Integer top(GroupEvent e, ItemLookup lookup)
	{
		Integer best = null;
		long bestValue = -1;
		for (Entry<Integer, Integer> i : e.items.entrySet())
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

	/**
	 * "Draconic visage 1.2M": the item, and at the smallest size only its value (the picture says what it is).
	 * A drop with no item left says the source.
	 */
	private static Part drop(GroupEvent e, ItemLookup lookup, int tier)
	{
		Integer id = top(e, lookup);
		if (id == null)
		{
			return new Part(null, e.text, e.text);
		}
		String name = lookup.name(id);
		long value = EventText.value(e.items, lookup);
		String worth = value > 0 ? " " + lookup.amount(value) : "";
		String withIcon = tier == 0 && value > 0 ? lookup.amount(value) : tier == 2 ? name + worth : name;
		return new Part(Icon.item(id), withIcon, tier == 0 ? name : name + worth);
	}
}
