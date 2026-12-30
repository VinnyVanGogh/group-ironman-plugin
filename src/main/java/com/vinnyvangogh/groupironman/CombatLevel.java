package com.vinnyvangogh.groupironman;

import java.util.Map;
import net.runelite.api.Experience;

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
		return Experience.getCombatLevel(attack, strength, defence, hitpoints, magic, ranged, prayer);
	}

	private static int real(Map<String, MemberStats.Level> skills, String name)
	{
		MemberStats.Level l = skills.get(name);
		return l == null ? 0 : l.real;
	}
}
