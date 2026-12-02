package com.vinnyvangogh.groupironman;

import java.util.Map;

/** The game's combat level formula, from real (not boosted) levels. */
final class CombatLevel
{
	private CombatLevel()
	{
	}

	/** Combat level from the shared skills; 0 when the member shares none of the combat skills. */
	static int of(Map<String, MemberStats.Level> skills)
	{
		int attack = real(skills, "Attack");
		int strength = real(skills, "Strength");
		int defence = real(skills, "Defence");
		int hitpoints = real(skills, "Hitpoints");
		int prayer = real(skills, "Prayer");
		int ranged = real(skills, "Ranged");
		int magic = real(skills, "Magic");
		if (attack == 0 || strength == 0 || defence == 0 || hitpoints == 0 || ranged == 0 || magic == 0)
		{
			return 0;
		}
		double base = 0.25 * (defence + hitpoints + prayer / 2);
		double melee = 0.325 * (attack + strength);
		double range = 0.325 * (ranged / 2 + ranged);
		double mage = 0.325 * (magic / 2 + magic);
		return (int) (base + Math.max(melee, Math.max(range, mage)));
	}

	private static int real(Map<String, MemberStats.Level> skills, String name)
	{
		MemberStats.Level l = skills.get(name);
		return l == null ? 0 : l.real;
	}
}
