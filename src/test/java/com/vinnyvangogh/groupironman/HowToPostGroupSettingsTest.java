package com.vinnyvangogh.groupironman;

import com.google.gson.Gson;
import java.util.EnumSet;
import java.util.Map;
import org.junit.Test;
import static com.vinnyvangogh.groupironman.EventFixtures.NOW;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * How to post (combine level-ups, group posts, plain text, screenshots, pickup shot and wait, grave picture,
 * repost board) as leader-controlled group settings (RUNELITE-210, Board card 3026). Discord Runner owns these
 * settings; GIM carries the leader's choice to each member's Runner in the {@code settings} message's
 * {@code howToPost} (contract v1.1). A choice the leader leaves to each member is never sent.
 */
public class HowToPostGroupSettingsTest
{
	private static final GroupIronmanConfig DEFAULTS = new GroupIronmanConfig()
	{
	};

	private static final String[] KEYS = {GroupSettingsSchema.COMBINE_LEVELS, GroupSettingsSchema.GROUP_POSTS,
		GroupSettingsSchema.STYLE, GroupSettingsSchema.SCREENSHOT, GroupSettingsSchema.PICKUP_SHOT,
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
		values.put(GroupSettingsSchema.STYLE, 0L);
		values.put(GroupSettingsSchema.SCREENSHOT, 1L);
		values.put(GroupSettingsSchema.COMBINE_LEVELS, 120L);
		Map<String, Object> how = DiscordRunner.howToPost(afterSync(values));
		assertEquals("EMBED", how.get("style"));
		assertEquals(Boolean.TRUE, how.get("screenshot"));
		assertEquals(120L, how.get("combineLevelsMinutes"));
		assertEquals("only what the leader set", 3, how.size());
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
		GroupSettings.Change c = new GroupSettings.Change(NOW, "Alex", GroupSettingsSchema.STYLE,
			GroupSettingsSchema.OWN, 0);
		assertEquals("changed Post style from Each member's own to Rich embed", SettingsModel.change(c));
		GroupSettings.Change m = new GroupSettings.Change(NOW, "Alex", GroupSettingsSchema.COMBINE_LEVELS, 60, -1);
		assertEquals("changed Combine level-ups (minutes) from 60 to Each member's own", SettingsModel.change(m));
	}
}
