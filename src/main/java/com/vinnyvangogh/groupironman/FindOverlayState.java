package com.vinnyvangogh.groupironman;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * What the timed {@code ::find} overlay shows: the last answer, when it was
 * asked, and whether it was dismissed. Pure, so the timing is testable.
 * Written on the client thread and read by the overlay on the same thread.
 */
final class FindOverlayState
{
	private String query = "";
	private List<GroupSearch.Hit> hits = Collections.emptyList();
	private long shownAt;
	private boolean dismissed = true;

	void show(String query, List<GroupSearch.Hit> hits, long now)
	{
		this.query = query;
		this.hits = new ArrayList<>(hits);
		this.shownAt = now;
		this.dismissed = hits.isEmpty();
	}

	void dismiss()
	{
		dismissed = true;
	}

	String query()
	{
		return query;
	}

	boolean active(long now, long durationMs)
	{
		return !dismissed && !hits.isEmpty() && now - shownAt < durationMs;
	}

	/** The first {@code maxRows} hits while the overlay is up; none once it has timed out or been dismissed. */
	List<GroupSearch.Hit> visible(long now, long durationMs, int maxRows)
	{
		if (!active(now, durationMs))
		{
			return Collections.emptyList();
		}
		return hits.subList(0, Math.min(Math.max(0, maxRows), hits.size()));
	}

	/** How many hits {@link #visible} leaves out. */
	int hidden(long now, long durationMs, int maxRows)
	{
		return active(now, durationMs) ? hits.size() - visible(now, durationMs, maxRows).size() : 0;
	}
}
