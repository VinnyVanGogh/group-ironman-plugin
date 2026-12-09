package com.vinnyvangogh.groupironman;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;

/** GroupBoxOverlay caches its laid-out children across frames within a tick and refreshes on the next tick. */
public class GroupBoxOverlayCacheTest
{
	private static final BoxIcons.Source NO_ICONS = new BoxIcons.Source()
	{
		@Override
		public BufferedImage skill(String name)
		{
			return null;
		}

		@Override
		public BufferedImage item(int id)
		{
			return null;
		}
	};

	@Test
	public void renderRebuildsOncePerTickAndDropsStaleMembersOnNextTick()
	{
		AtomicInteger rosterReads = new AtomicInteger();
		GroupService service = new GroupService()
		{
			@Override
			GroupRoster roster()
			{
				rosterReads.incrementAndGet();
				return super.roster();
			}
		};
		long t0 = 1_000_000L;
		service.roster().seen("GIM2", new LastSeen(t0 - 60_000L, 480, false));
		service.roster().heard("GIM2", t0);
		service.roster().putStats("GIM2", new MemberStats(java.util.Collections.emptyMap(), 100, 100, 480, 0));
		rosterReads.set(0);

		GroupIronmanConfig cfg = new GroupIronmanConfig()
		{
			@Override
			public boolean overlayGroupBox()
			{
				return true;
			}
		};
		GroupBoxOverlay box = new GroupBoxOverlay(new ToastQueue(), cfg, service,
			() -> new EasterEggs.Settings(false, 0, 0), NO_ICONS);
		Graphics2D g = new BufferedImage(400, 200, BufferedImage.TYPE_INT_ARGB).createGraphics();
		g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
		try
		{
			// First frame builds the box once.
			assertNotNull(box.render(g, t0));
			int readsAfterFirst = rosterReads.get();

			// Subsequent frames inside the same 600ms game tick reuse the cached blocks without reading the roster.
			for (int f = 1; f < 36; f++)
			{
				assertNotNull(box.render(g, t0 + f * 16L));
			}
			assertEquals("frames within one tick must not re-read roster/lastSeen", readsAfterFirst, rosterReads.get());

			// On the next tick, stale member is purged and rebuilt cleanly.
			service.roster().purge("GIM2"::equals);
			int readsBeforeNextTick = rosterReads.get();
			assertNotNull(box.render(g, t0 + GroupBoxOverlay.REFRESH_MS));
			assertEquals("next tick rebuilds from fresh roster", readsBeforeNextTick + 3, rosterReads.get());

			// Config change invalidation forces immediate rebuild even within the same tick.
			int readsBeforeInvalidate = rosterReads.get();
			box.invalidate();
			assertNotNull(box.render(g, t0 + GroupBoxOverlay.REFRESH_MS + 16L));
			assertEquals("invalidate rebuilds on next frame", readsBeforeInvalidate + 3, rosterReads.get());
		}
		finally
		{
			g.dispose();
		}
	}
}
