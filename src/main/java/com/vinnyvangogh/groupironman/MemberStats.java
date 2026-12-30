package com.vinnyvangogh.groupironman;

import java.util.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/**
 * A member's live state: real and boosted level per skill, run energy,
 * special attack, world and a coarse location.
 *
 * <p>Hitpoints and Prayer are not separate fields: current HP is the boosted
 * Hitpoints level and current prayer the boosted Prayer level, which is how
 * the game itself stores them.
 */
@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
final class MemberStats
{
	/** Real and boosted level. */
	@RequiredArgsConstructor
	@EqualsAndHashCode
	static final class Level
	{
		final int real;
		final int boosted;
	}

	private final Map<String, Level> skills;
	private final int runEnergy;
	private final int specialAttack;
	private final int world;
	private final int region;
	private final int x;
	private final int y;
	private final int plane;
	private final MemberStatus status;

	/** Without a position: what a part 2 sender sends. */
	MemberStats(Map<String, Level> skills, int runEnergy, int specialAttack, int world, int region)
	{
		this(skills, runEnergy, specialAttack, world, region, 0, 0, 0);
	}

	/**
	 * @param runEnergy percent, 0 to 100
	 * @param specialAttack percent, 0 to 100
	 * @param region the 64x64 map region id, or 0 when unknown
	 * @param x world tile x, or 0 when unknown (also inside instances, the real-world tile)
	 */
	MemberStats(Map<String, Level> skills, int runEnergy, int specialAttack, int world, int region, int x, int y,
		int plane)
	{
		this(skills, runEnergy, specialAttack, world, region, x, y, plane, MemberStatus.UNKNOWN);
	}

	/** With the member's prayer switch and poison, venom and disease. */
	MemberStats(Map<String, Level> skills, int runEnergy, int specialAttack, int world, int region, int x, int y,
		int plane, MemberStatus status)
	{
		this.status = status == null ? MemberStatus.UNKNOWN : status;
		this.skills = Collections.unmodifiableMap(new LinkedHashMap<>(skills));
		this.runEnergy = runEnergy;
		this.specialAttack = specialAttack;
		this.world = world;
		this.region = region;
		this.x = x;
		this.y = y;
		this.plane = plane;
	}

	/** True when something other than skills differs, or the member moved at least {@code tiles}. */
	boolean changedFrom(MemberStats o, int tiles)
	{
		return runEnergy != o.runEnergy || specialAttack != o.specialAttack || world != o.world || region != o.region
			|| plane != o.plane || Math.abs(x - o.x) + Math.abs(y - o.y) >= tiles || !status.equals(o.status);
	}

	MemberStats withSkills(Map<String, Level> skills)
	{
		return new MemberStats(skills, runEnergy, specialAttack, world, region, x, y, plane, status);
	}

	/** Combat level from the shared real levels; 0 when the combat skills are not all shared. */
	int combatLevel()
	{
		return CombatLevel.of(skills);
	}

	boolean hasPosition()
	{
		return x > 0 && y > 0;
	}
}
