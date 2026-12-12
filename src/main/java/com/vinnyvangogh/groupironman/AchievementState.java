package com.vinnyvangogh.groupironman;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * One member's quest points, quest states and achievement diary tiers, shared with the group so the Compare tab,
 * the member card and the quest-needs list can read them. Built through {@link #of}, which clamps what a hostile
 * sender could use to hurt a receiver.
 *
 * <p>Diaries are one 4-bit mask per area, bit 0 easy up to bit 3 elite ({@link Tier}).
 */
final class AchievementState
{
	static final int MAX_QUESTS = 400;
	static final int MAX_AREAS = 30;
	static final int MAX_NAME = 80;
	static final int MAX_QP = 1000;
	static final int TIER_MASK = 0b1111;

	enum Tier
	{
		EASY, MEDIUM, HARD, ELITE
	}

	private final int questPoints;
	private final Set<String> finished;
	private final Set<String> started;
	private final Map<String, Integer> diaries;

	/** Combat task points, tier (0 none, 1 easy up to 6 grandmaster), log slots and log size; -1 when not sent. */
	private final int caPoints;
	private final int caTier;
	private final int clogSlots;
	private final int clogTotal;

	static final int MAX_COUNT = 100_000;
	static final String[] CA_TIERS = {"None", "Easy", "Medium", "Hard", "Elite", "Master", "Grandmaster"};

	private AchievementState(int qp, Set<String> finished, Set<String> started, Map<String, Integer> diaries)
	{
		this(qp, finished, started, diaries, -1, -1, -1, -1);
	}

	private AchievementState(int qp, Set<String> finished, Set<String> started, Map<String, Integer> diaries,
		int caPoints, int caTier, int clogSlots, int clogTotal)
	{
		this.questPoints = qp;
		this.finished = Collections.unmodifiableSet(finished);
		this.started = Collections.unmodifiableSet(started);
		this.diaries = Collections.unmodifiableMap(diaries);
		this.caPoints = count(caPoints);
		this.caTier = caTier < 0 || caTier >= CA_TIERS.length ? -1 : caTier;
		this.clogSlots = count(clogSlots);
		this.clogTotal = count(clogTotal);
	}

	private static int count(int n)
	{
		return n < 0 || n > MAX_COUNT ? -1 : n;
	}

	/** This state with combat task and collection log counts; -1 for any not known. */
	AchievementState withTasks(int caPoints, int caTier, int clogSlots, int clogTotal)
	{
		return new AchievementState(questPoints, new TreeSet<>(finished), new TreeSet<>(started),
			new TreeMap<>(diaries), caPoints, caTier, clogSlots, clogTotal);
	}

	/** Combat task points, -1 when not sent (an older client). */
	int caPoints()
	{
		return caPoints;
	}

	/** 0 none, 1 easy up to 6 grandmaster; -1 when not sent. */
	int caTier()
	{
		return caTier;
	}

	int clogSlots()
	{
		return clogSlots;
	}

	int clogTotal()
	{
		return clogTotal;
	}

	/** The tier reached with {@code points}, from the tier thresholds the game holds; -1 when they are not loaded. */
	static int caTier(int points, int... thresholds)
	{
		if (points < 0 || thresholds.length == 0 || thresholds[0] <= 0)
		{
			return -1;
		}
		int tier = 0;
		for (int t : thresholds)
		{
			if (t > 0 && points >= t)
			{
				tier++;
			}
		}
		return tier;
	}

	static AchievementState of(int qp, Collection<String> finished, Collection<String> started,
		Map<String, Integer> diaries)
	{
		Set<String> f = names(finished);
		Set<String> s = names(started);
		s.removeAll(f);
		Map<String, Integer> d = new TreeMap<>();
		if (diaries != null)
		{
			for (Map.Entry<String, Integer> e : new TreeMap<>(diaries).entrySet())
			{
				String name = e.getKey() == null ? "" : e.getKey().trim();
				int mask = e.getValue() == null ? 0 : e.getValue() & TIER_MASK;
				if (d.size() < MAX_AREAS && !name.isEmpty() && name.length() <= MAX_NAME)
				{
					d.put(name, mask);
				}
			}
		}
		return new AchievementState(Math.max(0, Math.min(MAX_QP, qp)), f, s, d);
	}

	private static Set<String> names(Collection<String> in)
	{
		Set<String> out = new TreeSet<>();
		if (in != null)
		{
			for (String n : in)
			{
				if (out.size() >= MAX_QUESTS)
				{
					break;
				}
				if (n != null && !n.trim().isEmpty() && n.length() <= MAX_NAME)
				{
					out.add(n);
				}
			}
		}
		return out;
	}

	int questPoints()
	{
		return questPoints;
	}

	boolean finished(String quest)
	{
		return finished.contains(quest);
	}

	Set<String> finished()
	{
		return finished;
	}

	/** Started and not finished. */
	Set<String> inProgress()
	{
		return started;
	}

	Map<String, Integer> diaries()
	{
		return diaries;
	}

	/** The tier mask for an area, 0 when unknown. */
	int diaryTiers(String area)
	{
		Integer m = diaries.get(area);
		return m == null ? 0 : m;
	}

	/** Tiers done across every area, for a one-number comparison. */
	int diaryTiersDone()
	{
		int n = 0;
		for (int m : diaries.values())
		{
			n += Integer.bitCount(m);
		}
		return n;
	}

	static boolean tierDone(int mask, Tier t)
	{
		return (mask & (1 << t.ordinal())) != 0;
	}

	@Override
	public boolean equals(Object o)
	{
		if (!(o instanceof AchievementState))
		{
			return false;
		}
		AchievementState a = (AchievementState) o;
		return questPoints == a.questPoints && finished.equals(a.finished) && started.equals(a.started)
			&& diaries.equals(a.diaries) && caPoints == a.caPoints && caTier == a.caTier && clogSlots == a.clogSlots
			&& clogTotal == a.clogTotal;
	}

	@Override
	public int hashCode()
	{
		return Objects.hash(questPoints, finished, started, diaries, caPoints, caTier, clogSlots, clogTotal);
	}
}
