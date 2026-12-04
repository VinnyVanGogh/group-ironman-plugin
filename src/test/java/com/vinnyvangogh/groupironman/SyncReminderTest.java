package com.vinnyvangogh.groupironman;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SyncReminderTest
{
	@Test
	public void remindsOnlyWhenTheMemberCouldJoinButHasNot()
	{
		for (GroupSync.State s : GroupSync.State.values())
		{
			boolean expected = s == GroupSync.State.READY || s == GroupSync.State.STALE;
			assertEquals(s.name(), expected, SyncReminder.due(s));
		}
	}

	@Test
	public void neverNagsASoloPlayerOrAnotherParty()
	{
		// Sync switched off is the player's choice; another party is theirs too (Switch is in the panel).
		assertFalse(SyncReminder.due(GroupSync.State.OFF));
		assertFalse(SyncReminder.due(GroupSync.State.OTHER_PARTY));
		assertFalse(SyncReminder.due(GroupSync.State.CONNECTED));
	}

	@Test
	public void bannerIsHiddenUntilShownAndOffersTheJoinClick()
	{
		SyncReminder r = new SyncReminder(null);
		assertFalse(r.shown());
		assertFalse(hasJoin(r));
		r.show(true);
		assertTrue(r.shown());
		assertTrue(hasJoin(r));
		r.show(true);
		assertEquals(1, r.getMenuEntries().size());
		r.show(false);
		assertFalse(r.shown());
		assertFalse(hasJoin(r));
	}

	@Test
	public void plainRightClickOffersJoinOnlyOverTheShownBanner()
	{
		SyncReminder r = new SyncReminder(null);
		r.getBounds().setBounds(100, 10, 120, 40);
		assertFalse("hidden banner offers nothing", r.offersJoinAt(110, 20));
		r.show(true);
		assertTrue(r.offersJoinAt(110, 20));
		assertFalse("outside the banner", r.offersJoinAt(10, 20));
		assertFalse("below the banner", r.offersJoinAt(110, 80));
		r.show(false);
		assertFalse("sync on again: banner gone", r.offersJoinAt(110, 20));
	}

	@Test
	public void drawnOnlyOnceTheShownBannerHasRendered()
	{
		java.awt.Graphics2D g = new java.awt.image.BufferedImage(300, 100, java.awt.image.BufferedImage.TYPE_INT_ARGB)
			.createGraphics();
		SyncReminder r = new SyncReminder(null);
		r.render(g);
		assertFalse("hidden banner is never drawn", r.drawn());
		r.show(true);
		assertFalse("shown but not rendered yet", r.drawn());
		r.render(g);
		assertTrue(r.drawn());
		r.show(false);
		assertFalse("hidden again: the next reminder waits again", r.drawn());
		g.dispose();
	}

	private static boolean hasJoin(SyncReminder r)
	{
		return r.getMenuEntries().stream().anyMatch(e -> SyncReminder.JOIN.equals(e.getOption()));
	}
}
