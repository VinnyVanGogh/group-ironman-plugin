package com.vinnyvangogh.groupironman;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** One group-storage visit is one line in the Group box, however many events the detector made of it. */
public class BoxStorageTest
{
	private static final long NOW = EventFixtures.NOW;
	private final FakeItems items = new FakeItems();

	private static Map<Integer, Integer> map(int... pairs)
	{
		Map<Integer, Integer> m = new LinkedHashMap<>();
		for (int i = 0; i < pairs.length; i += 2)
		{
			m.put(pairs[i], pairs[i + 1]);
		}
		return m;
	}

	private static final Map<Integer, Integer> TOOK = map(FakeItems.SHARK, 107, FakeItems.COAL, 50,
		FakeItems.TROUT, 20, FakeItems.LOBSTER, 5);

	/** What EventDetect makes of one visit: deposit, withdrawal, summary and "took the last", all at one time. */
	private static List<GroupEvent> visit(String member, long at)
	{
		Map<Integer, Integer> put = map(FakeItems.AIR_RUNE, 1);
		return Arrays.asList(
			GroupEvent.of(GroupEvent.Type.STORAGE_LAST, at, member).items(map(FakeItems.COAL, 50)).build(),
			GroupEvent.of(GroupEvent.Type.STORAGE_SUMMARY, at, member).items(put).taken(TOOK).build(),
			GroupEvent.of(GroupEvent.Type.STORAGE_WITHDRAWAL, at, member).items(TOOK).build(),
			GroupEvent.of(GroupEvent.Type.STORAGE_DEPOSIT, at, member).items(put).build());
	}

	@Test
	public void theFourEventsOfOneVisitAreOneEvent()
	{
		List<GroupEvent> out = BoxText.stack(visit("GroupOtt", NOW - 1_000));
		assertEquals(1, out.size());
		assertEquals("GroupOtt", out.get(0).member);
		assertEquals(TOOK, out.get(0).taken);
		assertEquals(map(FakeItems.AIR_RUNE, 1), out.get(0).items);
	}

	@Test
	public void theLineIsOneShortSentenceWithMoreCountAndValue()
	{
		GroupEvent merged = BoxText.stack(visit("GroupOtt", NOW - 1_000)).get(0);
		BoxText.Line line = BoxText.format(merged, items, BoxSize.WIDE, false, BoxTimes.SHORT, NOW);
		assertTrue(line.detail, line.detail.startsWith("took 107 Shark +3 more ("));
		assertTrue(line.detail, line.detail.contains(" gp)"));
		assertTrue("keeps the last-of flag", line.detail.contains("emptied 1"));
		assertTrue("keeps the deposit", line.detail.contains("put in 1 Air rune"));
		assertFalse("no item list", line.detail.contains("Trout"));
		assertFalse(line.detail.contains(" x "));
	}

	@Test
	public void aLoneWithdrawalIsAlsoOneLine()
	{
		GroupEvent w = GroupEvent.of(GroupEvent.Type.STORAGE_WITHDRAWAL, NOW, "Alex")
			.items(map(FakeItems.SHARK, 3)).build();
		GroupEvent merged = BoxText.stack(Arrays.asList(w)).get(0);
		BoxText.Line line = BoxText.format(merged, items, BoxSize.WIDE, false, BoxTimes.SHORT, NOW);
		assertTrue(line.detail, line.detail.startsWith("took 3 Shark ("));
		assertFalse(line.detail.contains("more"));
	}

	@Test
	public void twoMembersOrFarApartVisitsStaySeparate()
	{
		List<GroupEvent> events = new java.util.ArrayList<>(visit("GroupOtt", NOW - 1_000));
		events.addAll(visit("Alex", NOW - 1_000));
		events.addAll(visit("GroupOtt", NOW - 600_000));
		assertEquals(3, BoxText.stack(events).size());
	}

	@Test
	public void theBoxShowsOnlyTheNewestNEventsAfterMerging()
	{
		List<GroupEvent> events = new java.util.ArrayList<>(visit("A", NOW - 1_000));
		events.addAll(visit("B", NOW - 100_000));
		events.addAll(visit("C", NOW - 200_000));
		events.addAll(visit("D", NOW - 300_000));
		List<GroupEvent> shown = BoxText.newest(events, 3);
		assertEquals(3, shown.size());
		assertEquals("A", shown.get(0).member);
		assertEquals("C", shown.get(2).member);
	}
}
