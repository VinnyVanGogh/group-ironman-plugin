package com.vinnyvangogh.groupironman;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.ToLongFunction;

/**
 * The Location tab's rows: one per member with world, area, distance from you and time online. Pure: shared stats
 * in, rows out. A member who is online but sends no position (location sharing off, or an older client) is
 * {@link Row#hidden}: nothing about where they are is guessed.
 */
final class LocationRows
{
	private LocationRows()
	{
	}

	static final class Row
	{
		final String name;
		final boolean you;
		final boolean online;
		/** Online with no position shared. */
		final boolean hidden;
		final int world;
		/** "Lumbridge", or "" when not known. */
		final String area;
		/** Tiles from you (the larger of the x and y gaps), -1 when either position is unknown or on another plane. */
		final int distance;
		/** When they came online, 0 when not known. */
		final long since;
		final int x;
		final int y;
		final int plane;

		Row(String name, boolean you, boolean online, boolean hidden, int world, String area, int distance, long since,
			int x, int y, int plane)
		{
			this.name = name;
			this.you = you;
			this.online = online;
			this.hidden = hidden;
			this.world = world;
			this.area = area;
			this.distance = distance;
			this.since = since;
			this.x = x;
			this.y = y;
			this.plane = plane;
		}

		boolean hasPosition()
		{
			return x > 0 && y > 0;
		}
	}

	/** You first, then online members nearest first (hidden and unknown distances after), then offline by name. */
	static final Comparator<Row> ORDER = Comparator.comparing((Row r) -> !r.you)
		.thenComparing(r -> !r.online)
		.thenComparingInt(r -> r.distance < 0 ? Integer.MAX_VALUE : r.distance)
		.thenComparing(r -> r.name, String.CASE_INSENSITIVE_ORDER);

	/**
	 * @param stats       members' shared stats (position, world, region), this player's own included
	 * @param heard       when each member was last heard from
	 * @param onlineSince when each member came online
	 */
	static List<Row> rows(Collection<String> roster, Map<String, MemberStats> stats, Map<String, Long> heard,
		ToLongFunction<String> onlineSince, RegionNames regions, String self, long now)
	{
		Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
		names.addAll(roster);
		names.addAll(stats.keySet());
		MemberStats me = self == null ? null : stats.get(self);
		List<Row> out = new ArrayList<>();
		for (String name : names)
		{
			boolean you = name.equalsIgnoreCase(self);
			MemberStats s = stats.get(name);
			boolean online = you || Presence.online(heard.getOrDefault(name, 0L), now);
			boolean placed = s != null && s.hasPosition();
			String area = s == null || regions == null ? null : regions.describe(s.region());
			out.add(new Row(name, you, online, online && !placed, s == null ? 0 : s.world(),
				placed && area != null ? area : "", distance(me, s), you ? 0 : onlineSince.applyAsLong(name),
				placed ? s.x() : 0, placed ? s.y() : 0, placed ? s.plane() : 0));
		}
		out.sort(ORDER);
		return out;
	}

	static int distance(MemberStats a, MemberStats b)
	{
		if (a == null || b == null || !a.hasPosition() || !b.hasPosition() || a.plane() != b.plane())
		{
			return -1;
		}
		return Math.max(Math.abs(a.x() - b.x()), Math.abs(a.y() - b.y()));
	}
}
