package com.vinnyvangogh.groupironman;

import java.util.List;
import org.junit.Test;
import static com.vinnyvangogh.groupironman.EventFixtures.NOW;
import static com.vinnyvangogh.groupironman.EventFixtures.items;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** A first untradeable drop is one line: the collection log slot wins over the unique, in either order. */
public class LogDedupeTest
{
	private final FakeItems lookup = new FakeItems();
	private final LogDedupe dedupe = new LogDedupe();

	private static GroupEvent unique(java.util.Map<Integer, Integer> items)
	{
		return GroupEvent.of(GroupEvent.Type.UNIQUE, NOW, "Alex").text("Animated armour").items(items).build();
	}

	@Test
	public void uniqueThenSlotDropsTheUnique()
	{
		dedupe.unique(unique(items(FakeItems.SHARK, 1)), lookup, NOW);
		dedupe.slot("Shark", lookup, NOW + 600);
		assertTrue(dedupe.due(NOW + LogDedupe.WINDOW_MS + 1).isEmpty());
	}

	@Test
	public void slotThenUniqueDropsTheUnique()
	{
		dedupe.slot("shark", lookup, NOW);
		dedupe.unique(unique(items(FakeItems.SHARK, 1)), lookup, NOW + 600);
		assertTrue(dedupe.due(NOW + LogDedupe.WINDOW_MS + 1).isEmpty());
	}

	@Test
	public void aRepeatDropWithNoSlotIsTheUniqueAlone()
	{
		GroupEvent u = unique(items(FakeItems.SHARK, 1));
		dedupe.unique(u, lookup, NOW);
		assertTrue(dedupe.due(NOW + 1).isEmpty());
		List<GroupEvent> out = dedupe.due(NOW + LogDedupe.WINDOW_MS);
		assertEquals(1, out.size());
		assertTrue(u == out.get(0));
	}

	@Test
	public void differentItemsKeepBoth()
	{
		dedupe.unique(unique(items(FakeItems.COAL, 1)), lookup, NOW);
		dedupe.slot("Shark", lookup, NOW + 100);
		List<GroupEvent> out = dedupe.due(NOW + LogDedupe.WINDOW_MS);
		assertEquals(1, out.size());
		assertEquals(items(FakeItems.COAL, 1), out.get(0).items);
	}

	@Test
	public void aSlotOnlyRemovesItsOwnItemFromAMixedDrop()
	{
		dedupe.unique(unique(items(FakeItems.SHARK, 1, FakeItems.COAL, 1)), lookup, NOW);
		dedupe.slot("Shark", lookup, NOW + 100);
		List<GroupEvent> out = dedupe.due(NOW + LogDedupe.WINDOW_MS);
		assertEquals(items(FakeItems.COAL, 1), out.get(0).items);
	}

	@Test
	public void aSlotThatIsSwitchedOffKeepsTheUniqueWhicheverComesFirst()
	{
		GroupEvent u = unique(items(FakeItems.SHARK, 1));
		dedupe.unique(u, lookup, NOW);
		dedupe.slot("Shark", lookup, NOW + 100, false);
		assertTrue(u == dedupe.due(NOW + LogDedupe.WINDOW_MS).get(0));

		LogDedupe other = new LogDedupe();
		other.slot("Shark", lookup, NOW, false);
		other.unique(u, lookup, NOW + 100);
		assertTrue(u == other.due(NOW + 100 + LogDedupe.WINDOW_MS).get(0));
	}

	@Test
	public void aSlotThatIsShownStillDropsTheUnique()
	{
		dedupe.unique(unique(items(FakeItems.SHARK, 1)), lookup, NOW);
		dedupe.slot("Shark", lookup, NOW + 100, true);
		assertTrue(dedupe.due(NOW + LogDedupe.WINDOW_MS + 1).isEmpty());
	}

	@Test
	public void anOldSlotDoesNotHideALaterUnique()
	{
		dedupe.slot("Shark", lookup, NOW);
		dedupe.unique(unique(items(FakeItems.SHARK, 1)), lookup, NOW + LogDedupe.WINDOW_MS + 1);
		assertEquals(1, dedupe.due(NOW + 2 * LogDedupe.WINDOW_MS + 2).size());
	}
}
