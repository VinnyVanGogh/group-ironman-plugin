package com.vinnyvangogh.groupironman;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.runelite.api.Skill;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Gear lines name the real items and offer only what the player's real skill levels can wear. */
public class GearRequirementsTest
{
	private static final ItemLookup NONE = new ItemLookup()
	{
		@Override
		public String name(int id)
		{
			return "item " + id;
		}

		@Override
		public long price(int id)
		{
			return 0;
		}
	};

	private static Map<Skill, Integer> defence(int level)
	{
		Map<Skill, Integer> out = new EnumMap<>(Skill.class);
		out.put(Skill.DEFENCE, level);
		out.put(Skill.STRENGTH, 99);
		return out;
	}

	private static GearChecks.Line helmet(Map<Skill, Integer> levels)
	{
		List<GearChecks.Line> lines = GearChecks.check(GearChecks.byId("slayer-fire"), Collections.emptySet(),
			Collections.emptyMap(), Collections.emptyMap(), Collections.emptyList(), "Me", NONE, levels);
		for (GearChecks.Line l : lines)
		{
			if (l.req.label.equals("Slayer helmet or Black mask"))
			{
				return l;
			}
		}
		throw new AssertionError("no helmet line: " + lines.size());
	}

	@Test
	public void labelNamesTheItemsNotSwitch()
	{
		for (GearChecks.Rule r : GearChecks.RULES)
		{
			for (GearChecks.Req q : r.reqs)
			{
				assertFalse(q.label, q.label.toLowerCase().contains("switch"));
			}
		}
		assertNotNull(helmet(defence(99)));
	}

	@Test
	public void tenDefenceCanWearEitherHelmetOrMask()
	{
		GearChecks.Line l = helmet(defence(10));
		assertEquals(GearChecks.State.MISSING, l.state);
		assertNull(l.lockedBy);
		assertTrue(l.options.contains("Slayer helmet"));
		assertTrue(l.options.contains("Black mask"));
		assertEquals(Arrays.asList("Slayer helmet (i)", "Slayer helmet", "Black mask (i)", "Black mask"), l.options);
	}

	@Test
	public void oneDefenceIsOfferedNothingAndToldWhatItNeeds()
	{
		GearChecks.Line l = helmet(defence(1));
		assertEquals(GearChecks.State.MISSING, l.state);
		assertTrue(l.options.isEmpty());
		assertEquals("10 Defence", l.lockedBy);
		assertFalse(l.requestable());
		assertFalse(l.nobody());
	}

	@Test
	public void aLockedLineIsNotPutOnTheShoppingList()
	{
		GearChecks.Plan plan = GearChecks.plan(Collections.singletonList(helmet(defence(1))));
		assertTrue(plan.empty());
		GearChecks.Plan wearable = GearChecks.plan(Collections.singletonList(helmet(defence(10))));
		assertEquals("Slayer helmet (i)", wearable.shop.get(0).name);
	}

	@Test
	public void unknownLevelsDoNotHideAnything()
	{
		GearChecks.Line l = helmet(Collections.emptyMap());
		assertEquals(4, l.options.size());
		assertNull(l.lockedBy);
	}

	@Test
	public void blackMaskAloneNeedsStrengthToo()
	{
		Map<Skill, Integer> levels = defence(10);
		levels.put(Skill.STRENGTH, 1);
		GearChecks.Line l = helmet(levels);
		assertEquals(Arrays.asList("Slayer helmet (i)", "Slayer helmet"), l.options);
	}

	@Test
	public void carryingItAlreadyIsNeverHiddenByLevels()
	{
		Map<Integer, Integer> worn = Collections.singletonMap(7, 1);
		ItemLookup lookup = new ItemLookup()
		{
			@Override
			public String name(int id)
			{
				return "Slayer helmet";
			}

			@Override
			public long price(int id)
			{
				return 0;
			}
		};
		List<GearChecks.Line> lines = GearChecks.check(GearChecks.byId("slayer-fire"), Collections.emptySet(),
			Collections.emptyMap(), worn, Collections.emptyList(), "Me", lookup, defence(1));
		for (GearChecks.Line l : lines)
		{
			if (l.req.label.startsWith("Slayer helmet"))
			{
				assertEquals(GearChecks.State.OK, l.state);
			}
		}
	}

	@Test
	public void teammateHoldingOnlyAnUnwearableItemDoesNotCount()
	{
		ItemLookup lookup = new ItemLookup()
		{
			@Override
			public String name(int id)
			{
				return "Black mask";
			}

			@Override
			public long price(int id)
			{
				return 0;
			}
		};
		List<GroupSearch.Source> sources = Collections.singletonList(
			new GroupSearch.Source("Alex", "bank", Collections.singletonMap(9, 1), -1));
		List<GearChecks.Line> lines = GearChecks.check(GearChecks.byId("slayer-fire"), Collections.emptySet(),
			Collections.emptyMap(), Collections.emptyMap(), sources, "Me", lookup, defence(1));
		for (GearChecks.Line l : lines)
		{
			if (l.req.label.startsWith("Slayer helmet"))
			{
				assertFalse(l.requestable());
			}
		}
	}
}
