package com.vinnyvangogh.groupironman;

import java.util.Map;
import java.util.function.ToIntFunction;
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
		return of(name -> skills.containsKey(name) ? skills.get(name).real : 0);
	}

	/** Combat level from each skill's real level by name, 0 for one not known; 0 when a combat skill is not known. */
	static int of(ToIntFunction<String> level)
	{
		int attack = level.applyAsInt("Attack");
		int strength = level.applyAsInt("Strength");
		int defence = level.applyAsInt("Defence");
		int hitpoints = level.applyAsInt("Hitpoints");
		int ranged = level.applyAsInt("Ranged");
		int magic = level.applyAsInt("Magic");
		if (attack == 0 || strength == 0 || defence == 0 || hitpoints == 0 || ranged == 0 || magic == 0)
		{
			return 0;
		}
		return Experience.getCombatLevel(attack, strength, defence, hitpoints, magic, ranged,
			level.applyAsInt("Prayer"));
	}
}
