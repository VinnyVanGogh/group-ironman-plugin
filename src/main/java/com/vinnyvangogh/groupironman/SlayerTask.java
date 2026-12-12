package com.vinnyvangogh.groupironman;

import java.util.Locale;

/**
 * A member's current Slayer task as their own client reads it from the game's Slayer varps: the creature, how many
 * are left, and the master who gave it. {@link #UNKNOWN} is a sender from before this was shared (drawn as a dash);
 * {@link #NONE} is a sender who says there is no task.
 */
final class SlayerTask
{
	/** Longest creature name kept; a decoded name past it is cut, not believed. */
	static final int MAX_NAME = 40;
	/** Most kills a task can have left; a decoded number above it is not believed. */
	static final int MAX_AMOUNT = 1000;

	static final SlayerTask UNKNOWN = new SlayerTask(false, "", 0, 0);
	static final SlayerTask NONE = new SlayerTask(true, "", 0, 0);

	private final boolean known;
	private final String creature;
	private final int amount;
	private final int master;

	private SlayerTask(boolean known, String creature, int amount, int master)
	{
		this.known = known;
		this.creature = creature;
		this.amount = amount;
		this.master = master;
	}

	/**
	 * @param creature the game's task name, any case ("MAGIC AXES"); tidied, never trusted
	 * @param amount kills left; 0 or less, or no creature, is no task
	 * @param master the game's Slayer master id ({@code VarbitID.SLAYER_MASTER}), 0 when unknown
	 */
	static SlayerTask of(String creature, int amount, int master)
	{
		String clean = creature == null ? "" : creature.replaceAll("<[^>]*>", "").trim();
		if (clean.length() > MAX_NAME)
		{
			clean = clean.substring(0, MAX_NAME);
		}
		if (clean.isEmpty() || amount <= 0)
		{
			return NONE;
		}
		return new SlayerTask(true, clean, Math.min(amount, MAX_AMOUNT), Math.max(0, master));
	}

	boolean known()
	{
		return known;
	}

	boolean active()
	{
		return known && amount > 0;
	}

	String creature()
	{
		return creature;
	}

	int amount()
	{
		return amount;
	}

	int master()
	{
		return master;
	}

	/** The master's name for the ids whose names are confirmed against the base client; null otherwise. */
	static String masterName(int id)
	{
		switch (id)
		{
			case 7:
				return "Krystilia";
			case 10:
				return "Mortimer";
			default:
				return null;
		}
	}

	/** "Task: 113 Magic axes (Krystilia)", "No task", or "Task: —" from a sender that does not share it. */
	String line()
	{
		if (!known)
		{
			return "Task: —";
		}
		if (!active())
		{
			return "No task";
		}
		String by = masterName(master);
		return "Task: " + amount + " " + sentence(creature) + (by == null ? "" : " (" + by + ")");
	}

	private static String sentence(String s)
	{
		String lower = s.toLowerCase(Locale.ROOT);
		return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
	}

	@Override
	public boolean equals(Object o)
	{
		if (!(o instanceof SlayerTask))
		{
			return false;
		}
		SlayerTask t = (SlayerTask) o;
		return known == t.known && amount == t.amount && master == t.master && creature.equals(t.creature);
	}

	@Override
	public int hashCode()
	{
		return (known ? 1 : 0) + amount * 3 + master * 31 + creature.hashCode() * 17;
	}
}
