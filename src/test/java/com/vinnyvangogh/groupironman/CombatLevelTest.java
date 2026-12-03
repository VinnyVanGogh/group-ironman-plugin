package com.vinnyvangogh.groupironman;

import static org.junit.Assert.assertEquals;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.Test;

public class CombatLevelTest
{
	private static Map<String, MemberStats.Level> skills(int att, int str, int def, int hp, int pray, int rng,
		int mag)
	{
		Map<String, MemberStats.Level> m = new LinkedHashMap<>();
		m.put("Attack", new MemberStats.Level(att, att));
		m.put("Strength", new MemberStats.Level(str, str));
		m.put("Defence", new MemberStats.Level(def, def));
		m.put("Hitpoints", new MemberStats.Level(hp, hp));
		m.put("Prayer", new MemberStats.Level(pray, pray));
		m.put("Ranged", new MemberStats.Level(rng, rng));
		m.put("Magic", new MemberStats.Level(mag, mag));
		return m;
	}

	@Test
	public void aFreshAccountIsLevelThree()
	{
		assertEquals(3, CombatLevel.of(skills(1, 1, 1, 10, 1, 1, 1)));
	}

	@Test
	public void maxedIs126()
	{
		assertEquals(126, CombatLevel.of(skills(99, 99, 99, 99, 99, 99, 99)));
	}

	@Test
	public void rangedAndMagicCountOneAndAHalfTimes()
	{
		// base 0.25*(1+10+0)=2.75; ranged 0.325*(floor(99/2)+99)=0.325*148=48.1; total 50.85
		assertEquals(50, CombatLevel.of(skills(1, 1, 1, 10, 1, 99, 1)));
	}

	@Test
	public void theBiggestOfMeleeRangedAndMagicWins()
	{
		assertEquals(CombatLevel.of(skills(60, 60, 40, 60, 30, 1, 1)),
			CombatLevel.of(skills(60, 60, 40, 60, 30, 55, 55)));
	}

	@Test
	public void memberWithoutCombatSkillsHasNone()
	{
		assertEquals(0, CombatLevel.of(new LinkedHashMap<>()));
		Map<String, MemberStats.Level> only = new LinkedHashMap<>();
		only.put("Prayer", new MemberStats.Level(70, 43));
		assertEquals(0, CombatLevel.of(only));
	}

	@Test
	public void statsCarryTheirCombatLevel()
	{
		MemberStats s = new MemberStats(skills(99, 99, 99, 99, 99, 99, 99), 100, 100, 302, 12850);
		assertEquals(126, s.combatLevel());
	}
}
