package com.vinnyvangogh.groupironman;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** What the Compare tab reads about each member, and two members' boss times side by side. */
public class GroupCompareTest
{
	private static GroupCompare.Figures fig(String name, Map<String, Double> bests)
	{
		return new GroupCompare.Figures(name, Collections.emptyMap(), PersonalBests.of(bests), -1, null);
	}

	@Test
	public void theFasterTimeIsNamedAndAnUnsharedOneIsNotALoss()
	{
		Map<String, Double> a = new HashMap<>();
		a.put("Zulrah", 70.0);
		a.put("Vorkath", 80.0);
		a.put("Nex", 200.0);
		Map<String, Double> b = new HashMap<>();
		b.put("Zulrah", 65.0);
		b.put("Vorkath", 80.0);
		assertEquals(Arrays.asList("Nex 3:20.0 / ?", "Vorkath 1:20.0 / 1:20.0  tie", "Zulrah 1:10.0 / 1:05.0  GIM2"),
			GroupCompare.bestLines(fig("GIM1", a), fig("GIM2", b)));
	}

	@Test
	public void sharedLevelsWinAndTheHiscoresFillInForWhoSharesNone()
	{
		GroupRoster roster = new GroupRoster();
		roster.putStats("GIM1", new MemberStats(Collections.singletonMap("Magic", new MemberStats.Level(70, 80)), 100, 100, 301,
			0));
		roster.hiscores().succeeded("GIM1", Collections.singletonMap("Magic", 60),
			Collections.singletonMap("Zulrah", 5), 1L);
		roster.hiscores().succeeded("GIM2", Collections.singletonMap("Magic", 50), Collections.emptyMap(), 1L);

		List<GroupCompare.Figures> f = GroupCompare.figures(roster, Arrays.asList("GIM1", "GIM2", "GIM3"),
			ProgressView.EMPTY);

		assertEquals("the real level, not the boosted one", 70, (int) f.get(0).levels.get("Magic"));
		assertEquals(5, (int) f.get(0).score("Zulrah"));
		assertEquals(50, (int) f.get(1).levels.get("Magic"));
		assertEquals("read, and none", 0, (int) f.get(1).score("Zulrah"));
		assertTrue(f.get(2).levels.isEmpty());
		assertNull("never read", f.get(2).score("Zulrah"));
		assertEquals(-1, f.get(2).questPoints);
	}
}
