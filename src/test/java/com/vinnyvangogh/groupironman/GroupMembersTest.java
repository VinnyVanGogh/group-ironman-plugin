package com.vinnyvangogh.groupironman;

import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class GroupMembersTest
{
	private static final GroupMembers GROUP = GroupMembers.of("GroupShip",
		Arrays.asList("Iron Alex", "Sam\u00A0Two", "<img=3>Kim"));

	@Test
	public void rosterMembersAreAcceptedWhateverTheSpacingOrCase()
	{
		assertEquals(GroupMembers.Verdict.ACCEPT, GROUP.check("iron alex"));
		assertEquals(GroupMembers.Verdict.ACCEPT, GROUP.check("Iron_Alex"));
		assertEquals(GroupMembers.Verdict.ACCEPT, GROUP.check("Sam Two"));
		assertEquals(GroupMembers.Verdict.ACCEPT, GROUP.check("Kim"));
	}

	@Test
	public void aStrangerIsFlaggedAndIgnored()
	{
		assertEquals(GroupMembers.Verdict.STRANGER, GROUP.check("Mallory"));
		assertFalse(GROUP.allows("Mallory"));
	}

	@Test
	public void beforeTheRosterArrivesNobodyIsAcceptedOrFlagged()
	{
		assertEquals(GroupMembers.Verdict.WAIT, GroupMembers.UNKNOWN.check("Iron Alex"));
		assertEquals(GroupMembers.Verdict.WAIT, GroupMembers.of("GroupShip", Collections.emptyList()).check("x"));
	}

	@Test
	public void namesAreShownAsTheGameSpellsThem()
	{
		assertEquals("GroupShip", GROUP.group());
		assertTrue(GROUP.names().contains("Iron Alex"));
		assertTrue(GROUP.names().contains("Sam Two"));
		assertTrue(GROUP.names().contains("Kim"));
		assertEquals(3, GROUP.names().size());
	}

	@Test
	public void keyCachesNormalizedNames()
	{
		String first = GroupMembers.key("<img=2>Iron_Bob");
		String second = GroupMembers.key("<img=2>Iron_Bob");
		assertEquals("iron bob", first);
		assertSame("repeated key lookups must return cached normalized string", first, second);

		String nbspFirst = GroupMembers.key("Sam\u00A0Two");
		String nbspSecond = GroupMembers.key("Sam\u00A0Two");
		assertEquals("sam two", nbspFirst);
		assertSame("no-break space names are cached too", nbspFirst, nbspSecond);
	}

	@Test
	public void keyCacheIsBoundedAndStillNormalizesAfterEviction()
	{
		String before = GroupMembers.key("<img=9>Cache_Evict_Target");
		assertEquals("cache evict target", before);
		for (int i = 0; i < 600; i++)
		{
			assertEquals("stranger " + i, GroupMembers.key("Stranger_" + i));
		}
		String after = GroupMembers.key("<img=9>Cache_Evict_Target");
		assertEquals("cache evict target", after);
		assertNotSame("cache clears when full so long sessions do not leak memory", before, after);
		assertSame("re-cached after eviction", after, GroupMembers.key("<img=9>Cache_Evict_Target"));
	}

	@Test
	public void displayStripsTagsAndNormalizesNoBreakSpace()
	{
		assertEquals("", GroupMembers.display(null));
		assertEquals("Iron Alex", GroupMembers.display("  Iron Alex  "));
		assertEquals("Sam Two", GroupMembers.display("Sam\u00A0Two"));
		assertEquals("Kim", GroupMembers.display("<img=3><col=ffffff>Kim "));
	}
}
