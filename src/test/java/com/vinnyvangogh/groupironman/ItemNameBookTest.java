package com.vinnyvangogh.groupironman;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Banks and Group storage hovers read "886 x Name", not "886 x item 11334". */
public class ItemNameBookTest
{
	private final Map<Integer, String> names = new HashMap<>();
	private final List<Integer> asked = new ArrayList<>();
	private final ItemNameBook book = new ItemNameBook(names, asked::add);

	private ItemLookup lookup()
	{
		return new ItemLookup()
		{
			@Override
			public String name(int id)
			{
				return book.name(id);
			}

			@Override
			public long price(int id)
			{
				return 0;
			}
		};
	}

	@Test
	public void aMissAsksForTheNameOnceAndTheNextDrawHasIt()
	{
		assertEquals("item 11334", book.name(11334));
		assertEquals("item 11334", book.name(11334));
		assertEquals(Collections.singletonList(11334), asked);
		names.put(11334, "Dragon pickaxe");
		assertEquals("Dragon pickaxe", book.name(11334));
	}

	@Test
	public void bankAndStorageHoverCarryTheItemName()
	{
		Map<Integer, Integer> counts = new HashMap<>();
		counts.put(11334, 886);
		counts.put(10129, 1);
		ItemLookup lookup = lookup();
		PanelModel.cells(counts, lookup, "", false);
		names.put(11334, "Dragon pickaxe");
		names.put(10129, "Rune pouch");
		for (PanelModel.ItemCell c : PanelModel.cells(counts, lookup, "", false))
		{
			assertFalse(c.tooltip(), c.tooltip().contains("item "));
		}
		assertTrue(PanelModel.cells(counts, lookup, "", false).stream()
			.anyMatch(c -> c.tooltip().equals("886 x Dragon pickaxe")));
	}

	@Test
	public void resetAsksAgain()
	{
		book.name(5);
		book.reset();
		book.name(5);
		assertEquals(2, asked.size());
	}
}
