package com.vinnyvangogh.groupironman;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;

public class ItemCountsPlaceholderTest
{
	private static final int GLORY = 1704;
	private static final int GLORY_PLACEHOLDER = 14_500;
	private static final int LAVA_STAFF = 3053;
	private static final int LAVA_STAFF_PLACEHOLDER = 14_501;
	private static final int ZOMBIE_AXE = 28_810;
	private static final int ZOMBIE_AXE_PLACEHOLDER = 28_811;

	/** Placeholder ids map back to the real item, exactly as ItemManager.canonicalize does. */
	private static int canonical(int id)
	{
		if (id == GLORY_PLACEHOLDER)
		{
			return GLORY;
		}
		if (id == LAVA_STAFF_PLACEHOLDER)
		{
			return LAVA_STAFF;
		}
		if (id == ZOMBIE_AXE_PLACEHOLDER)
		{
			return ZOMBIE_AXE;
		}
		return id;
	}

	private static boolean isPlaceholder(int id)
	{
		return id == GLORY_PLACEHOLDER || id == LAVA_STAFF_PLACEHOLDER || id == ZOMBIE_AXE_PLACEHOLDER;
	}

	private static void slot(Map<Integer, Integer> into, int id, int qty)
	{
		ItemCounts.addOwned(into, id, qty, ItemCountsPlaceholderTest::canonical, ItemCountsPlaceholderTest::isPlaceholder);
	}

	@Test
	public void placeholderOnlyBankIsEmpty()
	{
		Map<Integer, Integer> out = new HashMap<>();
		slot(out, GLORY_PLACEHOLDER, 0);
		assertTrue(out.isEmpty());
	}

	@Test
	public void placeholderWithNonZeroQuantityIsStillSkipped()
	{
		Map<Integer, Integer> out = new HashMap<>();
		slot(out, LAVA_STAFF_PLACEHOLDER, 1);
		assertTrue(out.isEmpty());
	}

	@Test
	public void placeholderBesideRealItemCountsOnlyReal()
	{
		Map<Integer, Integer> out = new HashMap<>();
		slot(out, GLORY_PLACEHOLDER, 0);
		slot(out, LAVA_STAFF, 1);
		assertEquals(1, out.size());
		assertEquals(Integer.valueOf(1), out.get(LAVA_STAFF));
	}

	@Test
	public void realGloryPlusItsPlaceholderCountsOnce()
	{
		Map<Integer, Integer> out = new HashMap<>();
		slot(out, GLORY, 1);
		slot(out, GLORY_PLACEHOLDER, 0);
		assertEquals(Integer.valueOf(1), out.get(GLORY));
	}

	@Test
	public void equippedItemPlusBankPlaceholderCountsAsOne()
	{
		Map<Integer, Integer> bank = new HashMap<>();
		slot(bank, ZOMBIE_AXE_PLACEHOLDER, 1);
		Map<Integer, Integer> worn = new HashMap<>();
		slot(worn, ZOMBIE_AXE, 1);

		long now = 1_000_000_000L;
		GroupRoster roster = new GroupRoster();
		roster.putBank("Member 1", new BankSnapshot(now - 60_000, bank));
		roster.putCarried("Member 1", new GroupCodec.Carried(Collections.emptyMap(), worn));

		ItemLookup lookup = new ItemLookup()
		{
			@Override
			public String name(int id)
			{
				return id == ZOMBIE_AXE ? "Zombie axe" : "item " + id;
			}

			@Override
			public long price(int id)
			{
				return 0;
			}
		};

		List<GroupSearch.Hit> hits = GroupSearch.hits("zombie axe", roster.searchSources(), lookup);
		assertEquals(1, hits.size());
		assertEquals("Member 1", hits.get(0).member);
		assertEquals("equipped", hits.get(0).where);
		assertEquals(1L, hits.get(0).quantity);
		long total = hits.stream().mapToLong(h -> h.quantity).sum();
		assertEquals(1L, total);

		List<PanelModel.FindRow> rows = PanelModel.find("zombie axe", roster, lookup, now);
		assertEquals(1, rows.size());
		assertEquals("Zombie axe - 1 equipped by Member 1", rows.get(0).text);
	}

	@Test
	public void quantityChangesAreUnaffected()
	{
		Map<Integer, Integer> out = new HashMap<>();
		slot(out, LAVA_STAFF, 3);
		slot(out, LAVA_STAFF, 2);
		assertEquals(Integer.valueOf(5), out.get(LAVA_STAFF));
		Map<Integer, Integer> none = new HashMap<>();
		slot(none, LAVA_STAFF, 0);
		assertTrue(none.isEmpty());
	}
}
