package com.vinnyvangogh.groupironman;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.function.IntUnaryOperator;
import org.junit.Test;
import static com.vinnyvangogh.groupironman.FakeItems.*;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** ::find chat icons (cached, capped) and the timed ::find overlay's state. */
public class FindIconsTest
{
	private static final long NOW = TimeUnit.DAYS.toMillis(100);
	private static final FakeItems ITEMS = new FakeItems();

	/** A registrar that counts how often each item is registered. */
	private static final class Counting implements IntUnaryOperator
	{
		final List<Integer> calls = new ArrayList<>();

		@Override
		public int applyAsInt(int itemId)
		{
			calls.add(itemId);
			return 100 + calls.size();
		}
	}

	@Test
	public void sameItemIsRegisteredOnceHoweverOftenYouFind()
	{
		Counting reg = new Counting();
		FindChatIcons icons = new FindChatIcons(reg, 200);
		String first = icons.tag(SHARK);
		for (int i = 0; i < 50; i++)
		{
			assertEquals(first, icons.tag(SHARK));
		}
		assertEquals(Collections.singletonList(SHARK), reg.calls);
		assertEquals("<img=101> ", first);
		assertEquals(1, icons.size());
	}

	@Test
	public void capIsRespectedAndTextIsTheFallback()
	{
		Counting reg = new Counting();
		FindChatIcons icons = new FindChatIcons(reg, 3);
		for (int id = 1; id <= 3; id++)
		{
			assertTrue(icons.tag(id).startsWith("<img="));
		}
		assertEquals("", icons.tag(4));
		assertEquals("", icons.tag(5));
		assertEquals(3, reg.calls.size());
		// An item that already has an icon still gets it once the cap is hit.
		assertTrue(icons.tag(2).startsWith("<img="));
		assertEquals(3, icons.size());
	}

	@Test
	public void failedRegistrationFallsBackToTextAndDoesNotUseUpTheCap()
	{
		FindChatIcons icons = new FindChatIcons(id -> -1, 2);
		assertEquals("", icons.tag(SHARK));
		assertEquals("", icons.tag(WHIP));
		assertEquals(0, icons.size());
	}

	@Test
	public void chatLineStartsWithTheIconAndOtherLinesDoNot()
	{
		FindChatIcons icons = new FindChatIcons(id -> 7, 200);
		FindStyle style = FindStyle.PLAIN.withIcons(icons::tag);
		GroupRoster roster = new GroupRoster();
		roster.putBank("Alex", new BankSnapshot(NOW, new TreeMap<>(Collections.singletonMap(SHARK, 2))));
		List<String> out = FindCommand.answer("Shark", roster.searchSources(), roster.log().entries(), ITEMS, NOW, style);
		assertEquals("Find Shark:", out.get(0));
		assertTrue(out.get(1), out.get(1).startsWith("<img=7> Shark: "));
	}

	@Test
	public void plainStyleAddsNoIconTags()
	{
		GroupRoster roster = new GroupRoster();
		roster.putBank("Alex", new BankSnapshot(NOW, new TreeMap<>(Collections.singletonMap(SHARK, 2))));
		List<String> out = FindCommand.answer("Shark", roster.searchSources(), roster.log().entries(), ITEMS, NOW,
			FindStyle.PLAIN);
		assertFalse(out.get(1).contains("<img"));
	}

	private static List<GroupSearch.Hit> hits(int n)
	{
		List<GroupSearch.Hit> out = new ArrayList<>();
		for (int i = 0; i < n; i++)
		{
			out.add(new GroupSearch.Hit(SHARK + i, "Item" + i, i + 1, "Alex", "bank", NOW));
		}
		return out;
	}

	@Test
	public void overlayHidesAfterTheDuration()
	{
		FindOverlayState s = new FindOverlayState();
		s.show("shark", hits(2), NOW);
		long sixty = TimeUnit.SECONDS.toMillis(60);
		assertEquals(2, s.visible(NOW + sixty - 1, sixty, 8).size());
		assertTrue(s.visible(NOW + sixty, sixty, 8).isEmpty());
		assertFalse(s.active(NOW + sixty, sixty));
	}

	@Test
	public void dismissHidesAtOnceAndANewFindShowsAgain()
	{
		FindOverlayState s = new FindOverlayState();
		long sixty = TimeUnit.SECONDS.toMillis(60);
		s.show("shark", hits(2), NOW);
		s.dismiss();
		assertTrue(s.visible(NOW + 1, sixty, 8).isEmpty());
		s.show("whip", hits(1), NOW + 5);
		assertEquals(1, s.visible(NOW + 6, sixty, 8).size());
		assertEquals("whip", s.query());
	}

	@Test
	public void maxRowsCapsTheRowsAndCountsTheRest()
	{
		FindOverlayState s = new FindOverlayState();
		long sixty = TimeUnit.SECONDS.toMillis(60);
		s.show("x", hits(12), NOW);
		assertEquals(5, s.visible(NOW, sixty, 5).size());
		assertEquals(7, s.hidden(NOW, sixty, 5));
	}

	@Test
	public void noResultsMeansNoOverlay()
	{
		FindOverlayState s = new FindOverlayState();
		s.show("zzz", Collections.<GroupSearch.Hit>emptyList(), NOW);
		assertFalse(s.active(NOW, TimeUnit.SECONDS.toMillis(60)));
	}
}
