package com.vinnyvangogh.groupironman;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Ranking, gaps, ties, filters and the stat list behind the Compare and Leaderboard tabs. */
public class SkillBoardTest
{
	private static final Map<String, Integer> NONE = Collections.emptyMap();

	private static SkillBoard.Entry entry(List<SkillBoard.Entry> ranked, String name)
	{
		return ranked.stream().filter(e -> e.name.equals(name)).findFirst().get();
	}

	private static GroupCompare.Figures fig(String name, int qp, Object... skillAndLevel)
	{
		Map<String, Integer> levels = new HashMap<>();
		for (int i = 0; i < skillAndLevel.length; i += 2)
		{
			levels.put((String) skillAndLevel[i], (Integer) skillAndLevel[i + 1]);
		}
		return new GroupCompare.Figures(name, levels, PersonalBests.EMPTY, qp, null);
	}

	@Test
	public void statsAreThe24SkillsThenTotalCombatAndQuestPoints()
	{
		assertEquals(27, SkillBoard.STATS.size());
		assertEquals("Attack", SkillBoard.STATS.get(0));
		assertTrue(SkillBoard.STATS.contains("Sailing"));
		assertEquals("Total level", SkillBoard.STATS.get(24));
		assertEquals("Combat level", SkillBoard.STATS.get(25));
		assertEquals("Quest points", SkillBoard.STATS.get(26));
	}

	@Test
	public void combatLevelFollowsTheOsrsFormulaAndIsUnknownWithoutAllSevenSkills()
	{
		GroupCompare.Figures f = fig("Member 1", 0, "Attack", 40, "Strength", 37, "Defence", 1, "Hitpoints", 37,
			"Prayer", 26, "Ranged", 9, "Magic", 44);
		// base 0.25*(1+37+13)=12.75, melee 25.025, magic 0.325*66=21.45
		assertEquals(37, (int) SkillBoard.value(f, "Combat level"));
		f.levels.remove("Prayer");
		assertNull(SkillBoard.value(f, "Combat level"));
		assertNull(SkillBoard.value(fig("Member 1", 0), "Combat level"));
	}

	@Test
	public void countsRankFromHiscoreScoresAndUnreadScoresAreUnknown()
	{
		GroupCompare.Figures a = new GroupCompare.Figures("A", NONE, PersonalBests.EMPTY, -1, Collections.singletonMap("Zulrah", 40));
		GroupCompare.Figures b = new GroupCompare.Figures("B", NONE, PersonalBests.EMPTY, -1, Collections.<String, Integer>emptyMap());
		GroupCompare.Figures c = fig("C", -1);
		assertEquals(40, (int) SkillBoard.value(a, "Zulrah"));
		assertEquals("read but unranked is zero", 0, (int) SkillBoard.value(b, "Zulrah"));
		assertNull("never read is unknown", SkillBoard.value(c, "Zulrah"));
		assertEquals(Collections.singletonList("Zulrah"),
			SkillBoard.activeCounts(Arrays.asList(a, b, c), StatCategory.BOSSING));
		assertTrue(SkillBoard.activeCounts(Arrays.asList(a, b, c), StatCategory.MINIGAMES).isEmpty());
	}

	@Test
	public void categoriesSplitTheHiscoreCounts()
	{
		assertTrue(StatCategory.BOSSING.names().contains("Zulrah"));
		assertTrue(StatCategory.ACTIVITIES.names().contains("Clue Scrolls (all)"));
		assertTrue(StatCategory.MINIGAMES.names().contains("Wintertodt"));
		assertFalse(StatCategory.BOSSING.names().contains("Wintertodt"));
		assertTrue(StatCategory.SKILLING.names().isEmpty());
	}

	@Test
	public void ranksHighestFirstAndSaysWhatItTakesToPassTheMemberAbove()
	{
		List<SkillBoard.Entry> r = SkillBoard.rank(Arrays.asList(
			fig("Member 1", 0, "Magic", 70), fig("Member 2", 0, "Magic", 90), fig("Member 3", 0, "Magic", 85)),
			"Magic");
		assertEquals(Arrays.asList("Member 2", "Member 3", "Member 1"), Arrays.asList(r.get(0).name, r.get(1).name,
			r.get(2).name));
		assertEquals(1, r.get(0).rank);
		assertEquals("leading by 5", r.get(0).hint);
		assertEquals("5 to pass Member 2", r.get(1).hint);
		assertEquals("15 to pass Member 3", r.get(2).hint);
		assertEquals(3, entry(r, "Member 1").rank);
	}

	@Test
	public void tiesShareARankAndTheNextRankSkips()
	{
		List<SkillBoard.Entry> r = SkillBoard.rank(Arrays.asList(
			fig("Member 1", 0, "Magic", 80), fig("Member 2", 0, "Magic", 80), fig("Member 3", 0, "Magic", 60)),
			"Magic");
		assertEquals(1, entry(r, "Member 1").rank);
		assertEquals(1, entry(r, "Member 2").rank);
		assertEquals(3, entry(r, "Member 3").rank);
		assertEquals("tied with Member 2", entry(r, "Member 1").hint);
		// Passing a tied pair means passing the first of them.
		assertEquals("20 to pass Member 1", entry(r, "Member 3").hint);
	}

	@Test
	public void unsharedFiguresAreUnrankedAndNeverCountedOrPassed()
	{
		List<SkillBoard.Entry> r = SkillBoard.rank(Arrays.asList(
			fig("Member 1", 0), fig("Member 2", 0, "Magic", 50)), "Magic");
		assertEquals("the unshared one is last", "Member 1", r.get(1).name);
		SkillBoard.Entry none = entry(r, "Member 1");
		assertEquals(0, none.rank);
		assertNull(none.value);
		assertEquals("not shared", none.hint);
		assertEquals("", entry(r, "Member 2").hint);
	}

	@Test
	public void totalLevelSumsSharedSkillsAndQuestPointsComeFromTheMember()
	{
		List<SkillBoard.Entry> total = SkillBoard.rank(Arrays.asList(
			fig("Member 1", 10, "Magic", 50, "Attack", 40), fig("Member 2", 30, "Magic", 60)), "Total level");
		assertEquals("Member 1", total.get(0).name);
		assertEquals(90, (int) total.get(0).value);
		assertEquals("all 24 skills at 99", 2376, SkillBoard.scale("Total level", total));
		assertEquals(126, SkillBoard.scale("Combat level", total));
		assertEquals(99, SkillBoard.scale("Magic", total));
		List<SkillBoard.Entry> qp = SkillBoard.rank(Arrays.asList(
			fig("Member 1", 10), fig("Member 2", 30), fig("Member 3", -1)), "Quest points");
		assertEquals("Member 2", qp.get(0).name);
		assertEquals("20 to pass Member 2", entry(qp, "Member 1").hint);
		assertEquals("the best figure fills the bar", 30, SkillBoard.scale("Quest points", qp));
		assertEquals(0, entry(qp, "Member 3").rank);
	}

	@Test
	public void rankingAnEmptyGroupIsEmpty()
	{
		assertTrue(SkillBoard.rank(Collections.<GroupCompare.Figures>emptyList(), "Magic").isEmpty());
	}
}
