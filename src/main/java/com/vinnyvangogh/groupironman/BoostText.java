package com.vinnyvangogh.groupironman;

import java.util.concurrent.TimeUnit;

/** Small text formats the group panel uses, kept pure so they are tested. */
final class BoostText
{
	private BoostText()
	{
	}

	/** "90" when unboosted, "90 (+8)" when boosted, "90 (-3)" when drained. */
	static String level(int real, int boosted)
	{
		int diff = boosted - real;
		if (diff == 0)
		{
			return Integer.toString(real);
		}
		return real + " (" + (diff > 0 ? "+" : "") + diff + ")";
	}

	/** "now", "8m", "2h", "3d": {@link #ago} without the words, for a tight overlay. */
	static String shortAgo(long now, long then)
	{
		long ms = now - then;
		if (ms < TimeUnit.MINUTES.toMillis(1))
		{
			return "now";
		}
		if (ms < TimeUnit.HOURS.toMillis(1))
		{
			return TimeUnit.MILLISECONDS.toMinutes(ms) + "m";
		}
		if (ms < TimeUnit.DAYS.toMillis(1))
		{
			return TimeUnit.MILLISECONDS.toHours(ms) + "h";
		}
		return TimeUnit.MILLISECONDS.toDays(ms) + "d";
	}

	/** {@link #ago} with the unit spelled out: "just now", "5 minutes ago", "3 hours ago", "1 day ago". */
	static String agoWords(long now, long then)
	{
		long ms = now - then;
		if (ms < TimeUnit.MINUTES.toMillis(1))
		{
			return "just now";
		}
		long n;
		String unit;
		if (ms < TimeUnit.HOURS.toMillis(1))
		{
			n = TimeUnit.MILLISECONDS.toMinutes(ms);
			unit = "minute";
		}
		else if (ms < TimeUnit.DAYS.toMillis(1))
		{
			n = TimeUnit.MILLISECONDS.toHours(ms);
			unit = "hour";
		}
		else
		{
			n = TimeUnit.MILLISECONDS.toDays(ms);
			unit = "day";
		}
		return n + " " + unit + (n == 1 ? "" : "s") + " ago";
	}

	/** "just now", "5m ago", "3h ago", "2d ago". A time ahead of now (clock skew) reads as just now. */
	static String ago(long now, long then)
	{
		long ms = now - then;
		if (ms < TimeUnit.MINUTES.toMillis(1))
		{
			return "just now";
		}
		if (ms < TimeUnit.HOURS.toMillis(1))
		{
			return TimeUnit.MILLISECONDS.toMinutes(ms) + "m ago";
		}
		if (ms < TimeUnit.DAYS.toMillis(1))
		{
			return TimeUnit.MILLISECONDS.toHours(ms) + "h ago";
		}
		return TimeUnit.MILLISECONDS.toDays(ms) + "d ago";
	}
}
