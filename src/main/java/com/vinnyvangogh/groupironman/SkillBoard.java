package com.vinnyvangogh.groupironman;

import java.util.*;
import lombok.RequiredArgsConstructor;

/**
 * The maths behind the Compare tab's Leaderboard, with no Swing: one stat ranked across the group. A figure nobody
 * shared is unknown: it is never ranked and never counts as a loss.
 */
final class SkillBoard
{
	static final String TOTAL = "Total level";
	static final String COMBAT = "Combat level";
	static final String QUEST_POINTS = "Quest points";

	/** The skill grid's tiles and the Compare table's rows: the skills, then total, combat level and quest points. */
	static final List<String> STATS;

	static
	{
		List<String> s = new ArrayList<>(PanelModel.SKILL_ORDER);
		Collections.addAll(s, TOTAL, COMBAT, QUEST_POINTS);
		STATS = Collections.unmodifiableList(s);
	}

	private SkillBoard()
	{
	}

	/** One member's place on the selected stat. */
	@RequiredArgsConstructor
	static final class Entry
	{
		final String name;
		/** Null when unknown. */
		final Integer value;
		/** 0 when the figure is unknown. */
		final int rank;
		/** "3 to pass Member 1", "leading by 4", "tied with Member 2", "not shared", or "" when nothing can be said. */
		final String hint;
	}

	/** The figure for one stat, or null when the member has not shared it. */
	static Integer value(GroupCompare.Figures f, String stat)
	{
		int v;
		switch (stat)
		{
			case TOTAL:
				v = f.levels.values().stream().mapToInt(Integer::intValue).sum();
				return v == 0 ? null : v;
			case COMBAT:
				v = f.levels.containsKey("Prayer") ? CombatLevel.of(s -> f.levels.getOrDefault(s, 0)) : 0;
				return v == 0 ? null : v;
			case QUEST_POINTS:
				return f.questPoints < 0 ? null : f.questPoints;
			default:
				// A skill reads the shared level; anything else is a hiscore count (kills, clues, minigames).
				return PanelModel.SKILL_ORDER.contains(stat) ? f.levels.get(stat) : f.score(stat);
		}
	}

	/**
	 * Everyone ranked on {@code stat}, highest first, ties sharing a rank (1, 1, 3) and listed in the members' own
	 * order; members with no figure follow, unranked.
	 */
	static List<Entry> rank(List<GroupCompare.Figures> members, String stat)
	{
		List<Entry> out = new ArrayList<>();
		List<Entry> unknown = new ArrayList<>();
		Map<String, Integer> values = new LinkedHashMap<>();
		for (GroupCompare.Figures f : members)
		{
			Integer v = value(f, stat);
			if (v == null)
			{
				unknown.add(new Entry(f.name, null, 0, "not shared"));
			}
			else
			{
				values.put(f.name, v);
			}
		}
		values.forEach((name, v) -> out.add(entry(values, name, v)));
		// Stable sort: ties keep the members' own order.
		out.sort(Comparator.comparingInt(e -> e.rank));
		out.addAll(unknown);
		return out;
	}

	private static Entry entry(Map<String, Integer> values, String name, int v)
	{
		int rank = 1;
		// The nearest higher figure's first holder, the best lower figure, and who shares this one.
		String above = null;
		int below = -1;
		List<String> tied = new ArrayList<>();
		for (Map.Entry<String, Integer> o : values.entrySet())
		{
			int n = o.getValue();
			if (n > v)
			{
				rank++;
				above = above == null || n < values.get(above) ? o.getKey() : above;
			}
			else if (n < v)
			{
				below = Math.max(below, n);
			}
			else if (!o.getKey().equals(name))
			{
				tied.add(o.getKey());
			}
		}
		String hint = above != null ? values.get(above) - v + " to pass " + above
			: !tied.isEmpty() ? "tied with " + String.join(", ", tied) : below < 0 ? "" : "leading by " + (v - below);
		return new Entry(name, v, rank, hint);
	}

	/** The counts in {@code category} that at least one of {@code members} has above zero, in the hiscores' order. */
	static List<String> activeCounts(List<GroupCompare.Figures> members, StatCategory category)
	{
		List<String> out = new ArrayList<>(category.names());
		out.removeIf(name -> members.stream().allMatch(f -> f.scores == null || f.score(name) <= 0));
		return out;
	}

	/** The bar's full scale: 99 for a skill, 126 for combat, all skills at 99 for total, else the best figure. */
	static int scale(String stat, List<Entry> ranked)
	{
		if (COMBAT.equals(stat))
		{
			return 126;
		}
		if (TOTAL.equals(stat))
		{
			return PanelModel.SKILL_ORDER.size() * 99;
		}
		Integer best = ranked.get(0).value;
		return PanelModel.SKILL_ORDER.contains(stat) ? 99 : best == null ? 1 : Math.max(1, best);
	}
}
