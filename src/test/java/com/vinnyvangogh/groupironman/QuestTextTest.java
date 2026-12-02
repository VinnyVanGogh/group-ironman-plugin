package com.vinnyvangogh.groupironman;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class QuestTextTest
{
	private static GroupEvent quest(long total, String gain)
	{
		return GroupEvent.of(GroupEvent.Type.QUEST, 1L, "GroupArk").text("Sheep Shearer").number(total).detail(gain)
			.build();
	}

	@Test
	public void showsTheGainAndTheTotal()
	{
		assertEquals(" (+1 QP, 100 total)", EventText.questPoints(quest(100, "1")));
	}

	@Test
	public void unknownGainShowsOnlyTheTotal()
	{
		assertEquals(" (100 QP total)", EventText.questPoints(quest(100, "")));
		assertEquals(" (100 QP total)", EventText.questPoints(quest(100, "x")));
	}

	@Test
	public void noTotalShowsNothing()
	{
		assertEquals("", EventText.questPoints(quest(0, "1")));
	}

	@Test
	public void trackerKeepsTheRiseOfTheLastQuest()
	{
		ProgressTracker t = new ProgressTracker(23);
		t.questPoints(99, 1L, "GroupArk");
		t.questPoints(100, 2L, "GroupArk");
		assertEquals(1, t.takeQpGain());
		assertEquals(0, t.takeQpGain());
	}
}
