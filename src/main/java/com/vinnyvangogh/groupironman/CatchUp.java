package com.vinnyvangogh.groupironman;

import java.util.ArrayList;
import java.util.List;

/**
 * The Group tab's catch-up checklist: what this player could open in game so the group sees fresh data. Pure, so the
 * freshness rules are tested without a panel.
 */
final class CatchUp
{
	static final long DAY_MS = 24L * 60 * 60 * 1000;
	static final long WEEK_MS = 7 * DAY_MS;

	private CatchUp()
	{
	}

	/**
	 * @param bankAt when this player's bank was last read, 0 never
	 * @param storageAt when anyone's group storage was last synced, 0 never
	 * @param clogAt when this player last opened a collection log page, 0 never
	 * @return what is stale: bank and storage after a day, the log after a week; empty when all are fresh
	 */
	static List<String> due(long now, long bankAt, long storageAt, long clogAt)
	{
		List<String> out = new ArrayList<>();
		if (bankAt <= 0 || now - bankAt > DAY_MS)
		{
			out.add("Open your bank");
		}
		if (storageAt <= 0 || now - storageAt > DAY_MS)
		{
			out.add("Open group storage");
		}
		if (clogAt <= 0 || now - clogAt > WEEK_MS)
		{
			out.add("Open your collection log");
		}
		return out;
	}
}
