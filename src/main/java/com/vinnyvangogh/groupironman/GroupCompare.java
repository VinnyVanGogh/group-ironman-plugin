package com.vinnyvangogh.groupironman;

import java.util.*;
import lombok.RequiredArgsConstructor;

/**
 * The figures behind the Compare tab, with no Swing and no game: what each member shares or the hiscores say, and two
 * members' boss times side by side (the ranking is {@link SkillBoard}). A figure nobody has shared is unknown, never a
 * loss.
 */
final class GroupCompare
{
	private GroupCompare()
	{
	}

	/** What one member has shared. */
	@RequiredArgsConstructor
	static final class Figures
	{
		final String name;
		/** Real levels by skill name; empty when none are known. */
		final Map<String, Integer> levels;
		final PersonalBests bests;
		/** -1 when unknown. */
		final int questPoints;
		/** Hiscore counts (kills, clues, minigames) by hiscore name; null until a lookup has read them. */
		final Map<String, Integer> scores;

		/** The count for a hiscore name: 0 when the hiscores were read and list none, null when never read. */
		Integer score(String hiscoreName)
		{
			return scores == null ? null : scores.getOrDefault(hiscoreName, 0);
		}
	}

	/** Each member's levels (shared, else the hiscores'), bests, quest points and hiscore counts, in that order. */
	static List<Figures> figures(GroupRoster roster, List<String> names, ProgressView progress)
	{
		Map<String, MemberStats> stats = roster.allStats();
		List<Figures> out = new ArrayList<>();
		for (String name : names)
		{
			Map<String, Integer> levels = realLevels(stats.get(name));
			HiscoreBook.Entry h = roster.hiscores().entry(name);
			AchievementState a = progress.achievements(name);
			out.add(new Figures(name, levels.isEmpty() && h != null ? h.levels : levels, progress.bests(name),
				a == null ? -1 : a.questPoints(), h == null ? null : h.scores));
		}
		return out;
	}

	/** Real (not boosted) levels by skill name; empty for a member who shares none. */
	static Map<String, Integer> realLevels(MemberStats stats)
	{
		Map<String, Integer> levels = new TreeMap<>();
		if (stats != null)
		{
			stats.skills().forEach((skill, l) -> levels.put(skill, l.real));
		}
		return levels;
	}

	/** One line per boss either has a best for, the faster one named: "Zulrah 1:10.0 / 1:05.0  GIM2". */
	static List<String> bestLines(Figures a, Figures b)
	{
		Set<String> bosses = new TreeSet<>(a.bests.all().keySet());
		bosses.addAll(b.bests.all().keySet());
		List<String> out = new ArrayList<>();
		for (String boss : bosses)
		{
			Double x = a.bests.get(boss);
			Double y = b.bests.get(boss);
			String faster = x == null || y == null ? "" : x.equals(y) ? "  tie" : "  " + (x < y ? a.name : b.name);
			out.add(boss + " " + time(x) + " / " + time(y) + faster);
		}
		return out;
	}

	private static String time(Double seconds)
	{
		return seconds == null ? "?" : PersonalBests.format(seconds);
	}
}
