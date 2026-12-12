package com.vinnyvangogh.groupironman;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/**
 * The Quests tab's grids, one column per member: quests, achievement diaries, collection log and combat tasks.
 * Pure: a {@link ProgressView} snapshot in, rows out. A member who shared nothing, or whose client is too old to
 * send a field, reads {@link #UNKNOWN} rather than zero.
 */
final class QuestBoard
{
	static final int UNKNOWN = -1;
	static final int NOT_STARTED = 0;
	static final int STARTED = 1;
	static final int DONE = 2;
	static final long WEEK_MS = 7L * 24 * 60 * 60_000L;

	private QuestBoard()
	{
	}

	/** One line of a grid: a label and one value per member, in the members' order. */
	static final class Row
	{
		final String label;
		final int[] values;

		Row(String label, int[] values)
		{
			this.label = label;
			this.values = values;
		}

		/** Members (of {@code members}, same order) whose value is known and below {@code full}. */
		List<String> missing(List<String> members, int full)
		{
			List<String> out = new ArrayList<>();
			for (int i = 0; i < values.length && i < members.size(); i++)
			{
				if (values[i] != UNKNOWN && values[i] < full)
				{
					out.add(members.get(i));
				}
			}
			return out;
		}
	}

	/**
	 * Every quest in {@code quests} matching {@code query} (case-insensitive, anywhere in the name), with each
	 * member's state; {@code missingOnly} keeps quests at least one member with data has not finished.
	 */
	static List<Row> quests(ProgressView p, List<String> members, Collection<String> quests, String query,
		boolean missingOnly)
	{
		String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
		List<Row> out = new ArrayList<>();
		for (String quest : quests)
		{
			if (!q.isEmpty() && !quest.toLowerCase(Locale.ROOT).contains(q))
			{
				continue;
			}
			int[] v = new int[members.size()];
			for (int i = 0; i < v.length; i++)
			{
				AchievementState a = p.achievements(members.get(i));
				v[i] = a == null ? UNKNOWN : a.finished(quest) ? DONE : a.inProgress().contains(quest) ? STARTED
					: NOT_STARTED;
			}
			Row row = new Row(quest, v);
			if (!missingOnly || !row.missing(members, DONE).isEmpty())
			{
				out.add(row);
			}
		}
		return out;
	}

	/** Every diary area any member sent, by name, each member's tier mask (bit 0 easy to bit 3 elite). */
	static List<Row> diaries(ProgressView p, List<String> members, String query)
	{
		String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
		Set<String> areas = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
		for (String m : members)
		{
			AchievementState a = p.achievements(m);
			if (a != null)
			{
				areas.addAll(a.diaries().keySet());
			}
		}
		List<Row> out = new ArrayList<>();
		for (String area : areas)
		{
			if (!q.isEmpty() && !area.toLowerCase(Locale.ROOT).contains(q))
			{
				continue;
			}
			int[] v = new int[members.size()];
			for (int i = 0; i < v.length; i++)
			{
				AchievementState a = p.achievements(members.get(i));
				v[i] = a == null ? UNKNOWN : a.diaryTiers(area);
			}
			out.add(new Row(area, v));
		}
		return out;
	}

	/** A member's log or combat task figures: {@link #UNKNOWN} where not sent. */
	static final class Totals
	{
		final String member;
		final int clogSlots;
		final int clogTotal;
		/** CLOG events in the shared log in the last week. */
		final int clogNew;
		final int caPoints;
		final int caTier;
		/** When this member last opened a collection log page, 0 when never seen. */
		long clogRead;

		Totals(String member, int clogSlots, int clogTotal, int clogNew, int caPoints, int caTier)
		{
			this.member = member;
			this.clogSlots = clogSlots;
			this.clogTotal = clogTotal;
			this.clogNew = clogNew;
			this.caPoints = caPoints;
			this.caTier = caTier;
		}

		String caTierName()
		{
			return caTier < 0 ? "" : AchievementState.CA_TIERS[caTier];
		}
	}

	static List<Totals> totals(ProgressView p, List<String> members, List<GroupEvent> feed, long now)
	{
		List<Totals> out = new ArrayList<>();
		for (String m : members)
		{
			AchievementState a = p.achievements(m);
			int fresh = 0;
			for (GroupEvent e : feed)
			{
				if (e.type == GroupEvent.Type.CLOG && m.equalsIgnoreCase(e.member) && now - e.at <= WEEK_MS)
				{
					fresh++;
				}
			}
			Totals t = a == null ? new Totals(m, UNKNOWN, UNKNOWN, fresh, UNKNOWN, UNKNOWN)
				: new Totals(m, a.clogSlots(), a.clogTotal(), fresh, a.caPoints(), a.caTier());
			ClogPages pages = p.clog(m);
			t.clogRead = pages == null ? 0 : pages.lastRead();
			out.add(t);
		}
		return out;
	}
}
