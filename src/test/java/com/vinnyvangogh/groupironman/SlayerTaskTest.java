package com.vinnyvangogh.groupironman;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import com.google.gson.Gson;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.Test;

public class SlayerTaskTest
{
	private static final Gson GSON = new Gson();
	private static final int KRYSTILIA = 7;
	private static final int MORTIMER = 10;

	private static MemberStats stats(MemberStatus status)
	{
		Map<String, MemberStats.Level> skills = new LinkedHashMap<>();
		skills.put("Prayer", new MemberStats.Level(70, 43));
		return new MemberStats(skills, 100, 100, 302, 12850, 0, 0, 0, status);
	}

	private static MemberStatus roundTrip(MemberStatus status)
	{
		return GroupCodec.decode(GSON, GroupCodec.encodeStats(GSON, stats(status))).stats.status();
	}

	@Test
	public void taskLineNamesAmountCreatureAndMaster()
	{
		assertEquals("Task: 113 Magic axes (Krystilia)", SlayerTask.of("MAGIC AXES", 113, KRYSTILIA).line());
		assertEquals("Task: 40 Gargoyles (Mortimer)", SlayerTask.of("GARGOYLES", 40, MORTIMER).line());
	}

	@Test
	public void taskLineWithoutAKnownMasterLeavesTheBracketOut()
	{
		assertEquals("Task: 40 Gargoyles", SlayerTask.of("GARGOYLES", 40, 0).line());
		assertEquals("Task: 40 Gargoyles", SlayerTask.of("GARGOYLES", 40, 999).line());
	}

	@Test
	public void noTaskSaysNoTask()
	{
		assertEquals("No task", SlayerTask.NONE.line());
		assertEquals("No task", SlayerTask.of("MAGIC AXES", 0, KRYSTILIA).line());
		assertEquals("No task", SlayerTask.of("", 12, KRYSTILIA).line());
	}

	@Test
	public void anOlderMemberShowsADash()
	{
		assertEquals("Task: —", SlayerTask.UNKNOWN.line());
		assertFalse(SlayerTask.UNKNOWN.known());
		assertEquals(SlayerTask.UNKNOWN, Shorthand.NO_STATUS.task());
	}

	@Test
	public void creatureNameIsTidied()
	{
		assertEquals("Task: 5 Tztok-jad", SlayerTask.of("<col=ff0000>TZTOK-JAD</col> ", 5, 0).line());
		assertEquals(SlayerTask.MAX_NAME, SlayerTask.of("x".repeat(500), 5, 0).creature().length());
	}

	@Test
	public void taskSurvivesTheWire()
	{
		MemberStatus s = Shorthand.NO_STATUS.withTask(SlayerTask.of("MAGIC AXES", 113, KRYSTILIA));
		assertEquals(s.task(), roundTrip(s).task());
		assertEquals("Task: 113 Magic axes (Krystilia)", roundTrip(s).task().line());
	}

	@Test
	public void noTaskSurvivesTheWireAsNoTaskNotAsUnknown()
	{
		MemberStatus s = Shorthand.NO_STATUS.withTask(SlayerTask.NONE);
		assertEquals("No task", roundTrip(s).task().line());
	}

	@Test
	public void aSenderFromBeforeTasksDecodesAsUnknown()
	{
		String wire = GroupCodec.encodeStats(GSON, stats(Shorthand.NO_STATUS));
		assertFalse(wire.contains("\"sa\""));
		assertEquals(SlayerTask.UNKNOWN, roundTrip(Shorthand.NO_STATUS).task());
	}

	@Test
	public void absurdAmountsAreNotBelieved()
	{
		assertEquals(SlayerTask.MAX_AMOUNT, SlayerTask.of("MAGIC AXES", 1_000_000, 0).amount());
	}
}
