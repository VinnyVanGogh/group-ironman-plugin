package com.vinnyvangogh.groupironman;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.Test;

public class StandInPosterTest
{
	private static final GroupEvent.Type Q = GroupEvent.Type.QUEST;
	private static final Set<GroupEvent.Type> NONE = EnumSet.noneOf(GroupEvent.Type.class);
	private static final Set<GroupEvent.Type> QUEST = EnumSet.of(Q);

	/** Posts for nobody, can post nothing: no Discord Runner. */
	private static StandInPoster.Capability noRunner()
	{
		return new StandInPoster.Capability(NONE, false, NONE, NONE);
	}

	/** Can post for itself and others. */
	private static StandInPoster.Capability capable()
	{
		return new StandInPoster.Capability(QUEST, false, NONE, QUEST);
	}

	private static boolean posts(String self, Map<String, StandInPoster.Capability> caps, List<String> online,
		String member)
	{
		return StandInPoster.posts(Q, member, caps, self, caps.get(GroupMembers.key(self)), online, true, "");
	}

	@Test
	public void memberWithoutRunnerIsPostedOnce()
	{
		Map<String, StandInPoster.Capability> caps = new HashMap<>();
		caps.put(GroupMembers.key("GroupArk"), noRunner());
		caps.put(GroupMembers.key("GroupOtt"), capable());
		assertTrue(posts("GroupOtt", caps, Collections.singletonList("GroupArk"), "GroupArk"));
	}

	@Test
	public void twoCapableClientsOnlyOnePosts()
	{
		Map<String, StandInPoster.Capability> caps = new HashMap<>();
		caps.put(GroupMembers.key("GroupArk"), noRunner());
		caps.put(GroupMembers.key("GroupOtt"), capable());
		caps.put(GroupMembers.key("GroupBo"), capable());
		boolean ott = posts("GroupOtt", caps, Arrays.asList("GroupArk", "GroupBo"), "GroupArk");
		boolean bo = posts("GroupBo", caps, Arrays.asList("GroupArk", "GroupOtt"), "GroupArk");
		assertTrue(ott ^ bo);
	}

	@Test
	public void theLeaderPostsWhenCapable()
	{
		Map<String, StandInPoster.Capability> caps = new HashMap<>();
		caps.put(GroupMembers.key("GroupArk"), noRunner());
		caps.put(GroupMembers.key("GroupOtt"), capable());
		caps.put(GroupMembers.key("GroupZed"), capable());
		assertTrue(StandInPoster.posts(Q, "GroupArk", caps, "GroupZed", capable(),
			Arrays.asList("GroupArk", "GroupOtt"), true, "GroupZed"));
		assertFalse(StandInPoster.posts(Q, "GroupArk", caps, "GroupOtt", capable(),
			Arrays.asList("GroupArk", "GroupZed"), true, "GroupZed"));
	}

	@Test
	public void anOptedOutMemberIsNeverPosted()
	{
		Map<String, StandInPoster.Capability> caps = new HashMap<>();
		caps.put(GroupMembers.key("GroupArk"), new StandInPoster.Capability(NONE, true, NONE, NONE));
		caps.put(GroupMembers.key("GroupOtt"), capable());
		assertFalse(posts("GroupOtt", caps, Collections.singletonList("GroupArk"), "GroupArk"));
		caps.put(GroupMembers.key("GroupArk"), new StandInPoster.Capability(NONE, false, QUEST, NONE));
		assertFalse(posts("GroupOtt", caps, Collections.singletonList("GroupArk"), "GroupArk"));
	}

	@Test
	public void aMemberWhoPostsForThemselvesIsNeverDoublePosted()
	{
		Map<String, StandInPoster.Capability> caps = new HashMap<>();
		caps.put(GroupMembers.key("GroupArk"), capable());
		caps.put(GroupMembers.key("GroupOtt"), capable());
		assertFalse(posts("GroupOtt", caps, Collections.singletonList("GroupArk"), "GroupArk"));
	}

	@Test
	public void aClientThatCannotPostNeverStandsIn()
	{
		Map<String, StandInPoster.Capability> caps = new HashMap<>();
		caps.put(GroupMembers.key("GroupArk"), noRunner());
		caps.put(GroupMembers.key("GroupOtt"), noRunner());
		assertFalse(posts("GroupOtt", caps, Collections.singletonList("GroupArk"), "GroupArk"));
	}

	@Test
	public void anUnheardMemberIsLeftToThemselves()
	{
		Map<String, StandInPoster.Capability> caps = new HashMap<>();
		caps.put(GroupMembers.key("GroupOtt"), capable());
		assertFalse(posts("GroupOtt", caps, Collections.singletonList("GroupArk"), "GroupArk"));
	}

	@Test
	public void roundTripsOverTheWire()
	{
		Gson gson = new Gson();
		StandInPoster.Capability c = new StandInPoster.Capability(QUEST, true, EnumSet.of(GroupEvent.Type.DROP),
			QUEST);
		String json = StandInPoster.encode(gson, c);
		assertTrue(StandInPoster.isCapability(gson, json));
		assertEquals(c, StandInPoster.decode(gson, json));
		assertNull(StandInPoster.decode(gson, "{\"v\":1,\"k\":\"posted\",\"p\":[]}"));
	}
}
