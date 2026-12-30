package com.vinnyvangogh.groupironman;

import java.util.*;
import lombok.RequiredArgsConstructor;

/**
 * "Who benefits most": ranks members for one item by how much it helps them, from what they share (levels, worn gear,
 * carried items). The game's item data comes through {@link Source}, so this is testable without a client.
 *
 * <p>Order: members who can use it now come first, the biggest stat upgrade over their current gear leading; then
 * members who cannot yet, the fewest levels short leading, unknown levels last; members who already own an equal or
 * better item are last, with no gain. An item with no stats has an upgrade of 0 for everyone, so the order falls to
 * usability.
 */
final class ItemBenefit
{
	private ItemBenefit()
	{
	}

	/** The game's item data, answered from RuneLite's item manager in the plugin. */
	interface Source
	{
		String name(int id);

		/** The equipment slot index, or -1 for something not worn. */
		int slot(int id);

		/** The item's bonuses, always in the same order; empty for an item with none. */
		int[] stats(int id);

		/** Skill requirements by skill name; empty when none are known. */
		Map<String, Integer> requirements(int id);
	}

	/** What one member shares that the ranking reads. */
	@RequiredArgsConstructor
	static final class Member
	{
		final String name;
		/** Empty when never shared: nothing is checked against them. */
		final Map<String, Integer> levels;
		/** Null when they never shared their worn and carried items: nothing is compared. */
		final Collection<Integer> worn;
		final Collection<Integer> carried;
	}

	@RequiredArgsConstructor
	private static final class Result
	{
		/** The lines' order: usable and not owned (0), then not yet usable (1), then owned (2). */
		final int group;
		/** The order within a group, lowest first. Ties keep the members' order (stable sort). */
		final int within;
		final String line;
	}

	/** The item, then one line per member, best first. */
	static List<String> lines(int id, Source src, Collection<Member> members)
	{
		Map<String, Integer> needs = src.requirements(id);
		List<Result> ranked = new ArrayList<>();
		for (Member m : members)
		{
			ranked.add(assess(id, src, needs, m));
		}
		ranked.sort(Comparator.<Result>comparingInt(r -> r.group).thenComparingInt(r -> r.within));
		List<String> out = new ArrayList<>();
		out.add(src.name(id) + ", best first:");
		ranked.forEach(r -> out.add(r.line));
		if (needs.isEmpty())
		{
			out.add("Level requirements for this item are not known, so \"can use it now\" only means nothing is"
				+ " known to block it.");
		}
		return out;
	}

	private static Result assess(int id, Source src, Map<String, Integer> needs, Member m)
	{
		int slot = src.slot(id);
		int worn = m.worn == null || slot < 0 ? -1
			: m.worn.stream().filter(w -> src.slot(w) == slot).findFirst().orElse(-1);
		int[] now = worn < 0 ? new int[0] : src.stats(worn);
		int upgrade = 0;
		boolean hasStats = false;
		int[] stats = src.stats(id);
		for (int i = 0; i < stats.length; i++)
		{
			hasStats |= stats[i] > 0;
			upgrade += Math.max(0, Math.max(0, stats[i]) - (i < now.length ? now[i] : 0));
		}
		// Known gear that already gives everything the item would counts as owning it.
		if (m.worn != null && (m.worn.contains(id) || m.carried.contains(id) || hasStats && upgrade == 0))
		{
			return new Result(2, 0, m.name + ": already has an equal or better one");
		}
		if (m.levels.isEmpty() && !needs.isEmpty())
		{
			return new Result(1, Integer.MAX_VALUE, m.name + ": levels unknown");
		}
		List<String> missing = new ArrayList<>();
		int levelsShort = 0;
		for (Map.Entry<String, Integer> need : needs.entrySet())
		{
			int level = need.getValue();
			int has = m.levels.getOrDefault(need.getKey(), 1);
			if (has < level)
			{
				levelsShort += level - has;
				missing.add("needs " + level + " " + need.getKey() + ", has " + has);
			}
		}
		if (levelsShort > 0)
		{
			return new Result(1, levelsShort, m.name + ": " + String.join("; ", missing));
		}
		return m.worn == null ? new Result(0, 0, m.name + ": can use it now, gear unknown")
			: new Result(0, -upgrade, m.name + ": can use it now, +" + upgrade + " vs "
				+ (worn < 0 ? "an empty slot" : src.name(worn)));
	}
}
