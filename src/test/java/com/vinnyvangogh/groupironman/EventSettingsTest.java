package com.vinnyvangogh.groupironman;

import java.lang.reflect.Proxy;
import java.util.EnumSet;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class EventSettingsTest
{
	private static final GroupIronmanConfig DEFAULTS = new GroupIronmanConfig()
	{
	};

	@Test
	public void everyKindHasADiscordAndAnOverlaySwitch()
	{
		for (GroupEvent.Type t : GroupEvent.Type.values())
		{
			assertTrue(t + " Discord switch", EventSettings.DISCORD.containsKey(t));
			assertTrue(t + " overlay switch", EventSettings.OVERLAY.containsKey(t));
		}
	}

	@Test
	public void aFreshInstallWantsNothing()
	{
		EventSettings s = Shorthand.events(DEFAULTS);
		// Online status defaults to Posts (Board 2026-11-10); nothing posts until Discord is turned on.
		// "Activity entered" is on by default too (Board 2026-11-18).
		assertEquals(EnumSet.of(GroupEvent.Type.ONLINE, GroupEvent.Type.ACTIVITY_START), s.discord);
		// Announcements and activity entered are the banners on by default (Board 2026-11-18); login alerts stay off.
		assertEquals(EnumSet.of(GroupEvent.Type.ANNOUNCEMENT, GroupEvent.Type.ACTIVITY_START), s.overlay);
		assertFalse(s.share);
		for (GroupEvent.Type t : GroupEvent.Type.values())
		{
			assertEquals(t == GroupEvent.Type.ONLINE || t == GroupEvent.Type.ANNOUNCEMENT
				|| t == GroupEvent.Type.ACTIVITY_START, s.wants(t));
		}
		assertEquals(1_000_000, s.dropMin);
		assertEquals(7, s.backAfterDays);
	}

	@Test
	public void eachSwitchTurnsOnItsOwnKindOnly()
	{
		// Through a config proxy, the way RuneLite reads settings: only discordPet and overlayDeath are on.
		GroupIronmanConfig config = (GroupIronmanConfig) Proxy.newProxyInstance(
			GroupIronmanConfig.class.getClassLoader(), new Class<?>[]{GroupIronmanConfig.class},
			(p, m, args) ->
			{
				if (m.getReturnType() == boolean.class)
				{
					return m.getName().equals("discordPet") || m.getName().equals("overlayDeath");
				}
				return m.getReturnType() == int.class ? 3 : null;
			});
		EventSettings s = Shorthand.events(config);
		assertEquals(EnumSet.of(GroupEvent.Type.PET), s.discord);
		assertEquals(EnumSet.of(GroupEvent.Type.DEATH), s.overlay);
		assertEquals(3, s.levelMin);
	}

	@Test
	public void eventTextCoversEveryKind()
	{
		FakeItems items = new FakeItems();
		for (GroupEvent.Type t : GroupEvent.Type.values())
		{
			assertTrue(t + " has words", EventText.LINES.containsKey(t) && EventText.TITLES.containsKey(t));
			assertFalse(EventText.describe(EventFixtures.sample(t), items).isEmpty());
		}
	}
}
