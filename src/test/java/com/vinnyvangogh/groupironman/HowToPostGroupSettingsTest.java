package com.vinnyvangogh.groupironman;

import com.google.gson.Gson;
import java.util.EnumSet;
import java.util.Map;
import org.junit.Test;
import static com.vinnyvangogh.groupironman.EventFixtures.NOW;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * How to post (combine level-ups, group posts, screenshots, pickup shot and wait, grave picture,
 * repost board) as leader-controlled group settings (RUNELITE-210, Board card 3026). Discord Runner owns these
 * settings; GIM carries the leader's choice to each member's Runner in the {@code settings} message's
 * {@code howToPost} (contract v1.1). A choice the leader leaves to each member is never sent.
 */
public class HowToPostGroupSettingsTest
{
	private static final GroupIronmanConfig DEFAULTS = new GroupIronmanConfig()
	{
	};

	/** The Post style a build before RUNELITE-681 saved (0 rich embed, 1 plain text): no longer a setting. */
	private static final String OLD_STYLE = "post.style";

	private static final String[] KEYS = {GroupSettingsSchema.COMBINE_LEVELS, GroupSettingsSchema.GROUP_POSTS,
		GroupSettingsSchema.SCREENSHOT, GroupSettingsSchema.PICKUP_SHOT,
		GroupSettingsSchema.PICKUP_MINUTES, GroupSettingsSchema.GRAVE_SHOT, GroupSettingsSchema.REPOST_BOARD};

	/** The leader saves, the document crosses the party as JSON, the member's client reads it. */
	private static GroupSettingsSchema.Resolved afterSync(Map<String, Long> leaderValues)
	{
		GroupSettings doc = GroupSettings.next(null, leaderValues, "Alex", GroupSigner.Identity.create(), NOW);
		Gson gson = new Gson();
		GovernanceCodec.Message m = GovernanceCodec.decode(gson, GovernanceCodec.encode(gson, doc));
		assertNotNull(m);
		assertTrue("the member accepts the leader's signature", m.settings.verify());
		return new GroupSettingsSchema.Resolved(DEFAULTS, m.settings);
	}

	@Test
	public void everyHowToPostSettingIsAGroupSettingInItsOwnSection()
	{
		for (String key : KEYS)
		{
			GroupSettingsSchema.Setting s = GroupSettingsSchema.get(key);
			assertNotNull(key, s);
			assertEquals(key, GroupSettingsSchema.HOW_TO_POST, s.section);
			assertEquals(key + " can be left to each member", GroupSettingsSchema.OWN, s.min);
		}
	}

	@Test
	public void aNewGroupLeavesHowToPostToEachMember()
	{
		Map<String, Long> seeded = GroupSettingsSchema.seed(DEFAULTS);
		for (String key : KEYS)
		{
			assertEquals(key, GroupSettingsSchema.OWN, (long) seeded.get(key));
		}
		assertTrue(DiscordRunner.howToPost(afterSync(seeded)).isEmpty());
	}

	@Test
	public void leaderChangesADiscordSettingAndTheMemberFollowsAfterSync()
	{
		Map<String, Long> values = GroupSettingsSchema.seed(DEFAULTS);
		values.put(GroupSettingsSchema.SCREENSHOT, 1L);
		values.put(GroupSettingsSchema.COMBINE_LEVELS, 120L);
		Map<String, Object> how = DiscordRunner.howToPost(afterSync(values));
		assertEquals(Boolean.TRUE, how.get("screenshot"));
		assertEquals(120L, how.get("combineLevelsMinutes"));
		assertEquals("only what the leader set", 2, how.size());
	}

	@Test
	public void thereIsNoPostStyleAndRunnerIsNeverSentOne()
	{
		assertNull("Runner posts embeds only", GroupSettingsSchema.get(OLD_STYLE));
		for (GroupSettingsSchema.Setting s : GroupSettingsSchema.ALL)
		{
			assertFalse(s.label, s.label.toLowerCase(java.util.Locale.ROOT).contains("post style"));
			assertFalse(s.label, s.display(s.max).toLowerCase(java.util.Locale.ROOT).contains("plain text"));
		}
		Map<String, Long> values = GroupSettingsSchema.seed(DEFAULTS);
		for (String key : KEYS)
		{
			values.put(key, GroupSettingsSchema.get(key).max);
		}
		assertFalse(DiscordRunner.howToPost(afterSync(values)).containsKey("style"));
	}

	@Test
	public void aPostStyleSavedByAnOlderBuildStillVerifiesAndIsIgnored()
	{
		// A document an older build signed with Post style = Plain text (1): its signature covers that value.
		GroupSigner.Identity leader = GroupSigner.Identity.create();
		Map<String, Long> saved = new java.util.TreeMap<>(GroupSettingsSchema.seed(DEFAULTS));
		saved.put(OLD_STYLE, 1L);
		saved.put(GroupSettingsSchema.SCREENSHOT, 1L);
		GroupSettings unsigned = new GroupSettings(1, NOW, "Alex", leader.publicKey(), saved,
			java.util.Collections.emptyList(), "");
		GroupSettings old = new GroupSettings(1, NOW, "Alex", leader.publicKey(), saved,
			java.util.Collections.emptyList(), leader.sign(unsigned.canonical()));
		Gson gson = new Gson();
		GovernanceCodec.Message m = GovernanceCodec.decode(gson, GovernanceCodec.encode(gson, old));
		assertNotNull(m);
		assertTrue("still the leader's valid signature", m.settings.verify());
		Map<String, Object> how = DiscordRunner.howToPost(new GroupSettingsSchema.Resolved(DEFAULTS, m.settings));
		assertFalse("no style on the wire", how.containsKey("style"));
		assertEquals(Boolean.TRUE, how.get("screenshot"));
		assertEquals(1, how.size());

		// The leader's next save drops it.
		GroupSettings next = GroupSettings.next(m.settings, saved, "Alex", leader, NOW + 1);
		assertFalse(next.values.containsKey(OLD_STYLE));
		assertTrue(next.verify());
	}

	@Test
	public void personalSettingsAreNeverCarried()
	{
		Map<String, Long> values = GroupSettingsSchema.seed(DEFAULTS);
		for (String key : KEYS)
		{
			values.put(key, GroupSettingsSchema.get(key).max);
		}
		Map<String, Object> how = DiscordRunner.howToPost(afterSync(values));
		for (String field : how.keySet())
		{
			String f = field.toLowerCase(java.util.Locale.ROOT);
			assertFalse(field, f.contains("url") || f.contains("webhook") || f.contains("mention")
				|| f.contains("poster") || f.contains("enabled"));
		}
		assertEquals(KEYS.length, how.size());
	}

	@Test
	public void anOlderClientKeepsItsOwnValueForKeysItDoesNotKnow()
	{
		// A newer build's key this build does not know: signed and kept, never read.
		Map<String, Long> values = GroupSettingsSchema.seed(DEFAULTS);
		values.put("post.someFutureChoice", 1L);
		GroupSettings doc = GroupSettings.next(null, values, "Alex", GroupSigner.Identity.create(), NOW);
		assertFalse(doc.values.containsKey("post.someFutureChoice"));

		// A document carrying it, as a newer build sends it over the party: read as signed, resolved by known keys only.
		Gson gson = new Gson();
		String json = GovernanceCodec.encode(gson, doc).replace("\"val\":{", "\"val\":{\"post.someFutureChoice\":1,");
		GovernanceCodec.Message m = GovernanceCodec.decode(gson, json);
		assertNotNull(m);
		GroupSettingsSchema.Resolved r = new GroupSettingsSchema.Resolved(DEFAULTS, m.settings);
		assertTrue(DiscordRunner.howToPost(r).isEmpty());

		// A group document from before how-to-post existed: every member keeps their own Runner setting.
		Map<String, Long> old = GroupSettingsSchema.seed(DEFAULTS);
		for (String key : KEYS)
		{
			old.remove(key);
		}
		assertTrue(DiscordRunner.howToPost(afterSync(old)).isEmpty());
	}

	@Test
	public void aMembersOptOutWinsOverTheGroupsPosting()
	{
		Map<String, Long> values = GroupSettingsSchema.seed(DEFAULTS);
		values.put(GroupSettingsSchema.discordKey(GroupEvent.Type.DROP), 1L);
		values.put(GroupSettingsSchema.SCREENSHOT, 1L);
		GroupSettingsSchema.Resolved r = afterSync(values);
		MemberPrefs out = new MemberPrefs(true, EnumSet.noneOf(GroupEvent.Type.class),
			EnumSet.noneOf(GroupEvent.Type.class));
		EventSettings mine = EventSettings.from(DEFAULTS, r, out, OnlineStatus.POSTS);
		assertTrue("\"Don't post my events\": nothing of this member's posts", mine.discord.isEmpty());
		assertTrue(mine.digest.isEmpty());
		EventSettings follows = EventSettings.from(DEFAULTS, r, MemberPrefs.NONE, OnlineStatus.POSTS);
		assertTrue(follows.discord.contains(GroupEvent.Type.DROP));
	}

	@Test
	public void outOfRangeValuesAreClampedOnTheWire()
	{
		Map<String, Long> values = GroupSettingsSchema.seed(DEFAULTS);
		values.put(GroupSettingsSchema.PICKUP_MINUTES, 0L);
		values.put(GroupSettingsSchema.COMBINE_LEVELS, 9999L);
		values.put(GroupSettingsSchema.GRAVE_SHOT, 42L);
		Map<String, Object> how = DiscordRunner.howToPost(afterSync(values));
		assertEquals("Pickup wait is 1 to 30", 1L, how.get("pickupMinutes"));
		assertEquals(240L, how.get("combineLevelsMinutes"));
		assertEquals("NONE", how.get("graveScreenshot"));
	}

	@Test
	public void historyNamesTheChoiceNotItsNumber()
	{
		GroupSettings.Change c = new GroupSettings.Change(NOW, "Alex", GroupSettingsSchema.GRAVE_SHOT,
			GroupSettingsSchema.OWN, 2);
		assertEquals("changed Grave picture from Each member's own to None", SettingsModel.change(c));
		GroupSettings.Change m = new GroupSettings.Change(NOW, "Alex", GroupSettingsSchema.COMBINE_LEVELS, 60, -1);
		assertEquals("changed Combine level-ups (minutes) from 60 to Each member's own", SettingsModel.change(m));
	}
}
