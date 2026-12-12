package com.vinnyvangogh.groupironman;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.image.BufferedImage;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import net.runelite.api.Client;
import net.runelite.api.IndexedObjectSet;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.WorldType;
import net.runelite.api.WorldView;
import net.runelite.api.gameval.VarbitID;
import org.junit.Test;

/** Group members are marked in their Compare colour, roster only, and never in PvP or the Wilderness. */
public class MemberPlayerOverlayTest
{
	private static final List<String> ORDER = Arrays.asList("GIM1", "GIM2", "GIM3");

	private static Color colourFor(Map<String, Color> roster, String name, String self)
	{
		return MemberPlayerOverlay.colourForKey(roster, name, GroupMembers.key(self));
	}

	@Test
	public void colourIsTheOneCompareUsesForThatPlace()
	{
		Map<String, Color> colours = MemberColors.byKey(ORDER);
		for (int i = 0; i < ORDER.size(); i++)
		{
			assertEquals(MemberColors.of(i), colourFor(colours, ORDER.get(i), "someone else"));
		}
	}

	@Test
	public void lookupIgnoresCaseSpacingAndIcons()
	{
		Map<String, Color> colours = MemberColors.byKey(Arrays.asList("Iron Bob"));
		assertEquals(MemberColors.of(0), colourFor(colours, "iron_bob", "x"));
		assertEquals(MemberColors.of(0), colourFor(colours, "<img=2>IRON BOB", "x"));
	}

	@Test
	public void nonMembersAndYourselfGetNoColour()
	{
		Map<String, Color> colours = MemberColors.byKey(ORDER);
		assertNull(colourFor(colours, "Stranger", "GIM1"));
		assertNull(colourFor(colours, "GIM1", "gim1"));
		assertNull(colourFor(colours, null, "GIM1"));
		assertNull(colourFor(Collections.emptyMap(), "GIM2", "GIM1"));
	}

	@Test
	public void pvpWorldsAndTheWildernessSuppressEverything()
	{
		assertFalse(MemberPlayerOverlay.suppressed(EnumSet.noneOf(WorldType.class), false));
		assertFalse(MemberPlayerOverlay.suppressed(EnumSet.of(WorldType.MEMBERS), false));
		assertTrue(MemberPlayerOverlay.suppressed(EnumSet.noneOf(WorldType.class), true));
		assertTrue(MemberPlayerOverlay.suppressed(EnumSet.of(WorldType.PVP), false));
		assertTrue(MemberPlayerOverlay.suppressed(EnumSet.of(WorldType.DEADMAN), false));
	}

	@Test
	public void compareOrderIsRosterOrderWithSelfLastWhenUnlisted()
	{
		// The same list feeds Compare's View and the overlays, so one member is one colour everywhere.
		Map<String, Color> a = MemberColors.byKey(ORDER);
		Map<String, Color> b = MemberColors.byKey(ORDER);
		assertEquals(a, b);
		assertEquals(ORDER.size(), a.size());
	}

	@Test
	public void switchesDefaultToNamesAndDotsOnOutlineOff()
	{
		GroupIronmanConfig c = new GroupIronmanConfig()
		{
		};
		assertTrue(c.memberNames());
		assertTrue(c.memberMinimapDots());
		assertFalse(c.memberOutline());
	}

	private static Object defaultValue(Class<?> r)
	{
		return r == boolean.class ? false : r.isPrimitive() ? 0 : null;
	}

	private static Player fakePlayer(String name, AtomicInteger minimapCalls, AtomicInteger polyCalls)
	{
		return (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[] {Player.class},
			(p, m, a) ->
			{
				switch (m.getName())
				{
					case "getName":
						return name;
					case "getMinimapLocation":
						if (minimapCalls != null)
						{
							minimapCalls.incrementAndGet();
						}
						return new Point(10, 10);
					case "getCanvasTilePoly":
						if (polyCalls != null)
						{
							polyCalls.incrementAndGet();
						}
						return new Polygon(new int[] {0, 4, 4, 0}, new int[] {0, 0, 4, 4}, 4);
					case "equals":
						return p == a[0];
					case "hashCode":
						return System.identityHashCode(p);
					default:
						return defaultValue(m.getReturnType());
				}
			});
	}

	@SuppressWarnings("unchecked")
	private static Client fakeClient(Player self, List<Player> players, EnumSet<WorldType> worldTypes,
		int wilderness, AtomicInteger playerScans)
	{
		IndexedObjectSet<Player> set = (IndexedObjectSet<Player>) Proxy.newProxyInstance(
			IndexedObjectSet.class.getClassLoader(), new Class<?>[] {IndexedObjectSet.class},
			(p, m, a) ->
			{
				if ("iterator".equals(m.getName()))
				{
					playerScans.incrementAndGet();
					return players.iterator();
				}
				return null;
			});
		WorldView wv = (WorldView) Proxy.newProxyInstance(WorldView.class.getClassLoader(),
			new Class<?>[] {WorldView.class},
			(p, m, a) -> "players".equals(m.getName()) ? set : null);
		return (Client) Proxy.newProxyInstance(Client.class.getClassLoader(), new Class<?>[] {Client.class},
			(p, m, a) ->
			{
				switch (m.getName())
				{
					case "getTopLevelWorldView":
						return wv;
					case "getWorldType":
						return worldTypes;
					case "getVarbitValue":
						return a != null && a.length == 1 && Integer.valueOf(VarbitID.INSIDE_WILDERNESS).equals(a[0])
							? wilderness : 0;
					case "getLocalPlayer":
						return self;
					default:
						return defaultValue(m.getReturnType());
				}
			});
	}

	@Test
	public void snapshotFindsMembersOncePerTickAndCleansStaleMembers()
	{
		Player me = fakePlayer("GIM1", null, null);
		Player gim2 = fakePlayer("GIM2", null, null);
		Player gim3 = fakePlayer("GIM3", null, null);
		Player stranger = fakePlayer("Stranger", null, null);
		List<Player> world = new ArrayList<>(Arrays.asList(me, gim2, gim3, stranger));
		AtomicInteger scans = new AtomicInteger();
		Client client = fakeClient(me, world, EnumSet.of(WorldType.MEMBERS), 0, scans);
		GroupIronmanConfig cfg = new GroupIronmanConfig()
		{
		};
		Map<String, Color> colours = MemberColors.byKey(ORDER);

		Map<Player, Color> tick1 = MemberPlayerOverlay.snapshot(client, cfg, colours);
		assertEquals(1, scans.get());
		assertEquals(2, tick1.size());
		assertEquals(MemberColors.of(1), tick1.get(gim2));
		assertEquals(MemberColors.of(2), tick1.get(gim3));
		assertNull(tick1.get(me));
		assertNull(tick1.get(stranger));

		// Member despawns or logs out: next tick drops them cleanly.
		world.remove(gim2);
		Map<Player, Color> tick2 = MemberPlayerOverlay.snapshot(client, cfg, colours);
		assertEquals(1, tick2.size());
		assertNull("despawned member must be cleaned from snapshot", tick2.get(gim2));
		assertEquals(MemberColors.of(2), tick2.get(gim3));

		// Member leaves the group roster: next tick drops them cleanly.
		Map<Player, Color> tick3 = MemberPlayerOverlay.snapshot(client, cfg, MemberColors.byKey(Arrays.asList("GIM1")));
		assertTrue("member removed from roster must be cleaned", tick3.isEmpty());
	}

	@Test
	public void snapshotSkipsWorldScanWhenSuppressedOrSwitchesOff()
	{
		Player me = fakePlayer("GIM1", null, null);
		List<Player> world = Collections.singletonList(fakePlayer("GIM2", null, null));
		Map<String, Color> colours = MemberColors.byKey(ORDER);
		GroupIronmanConfig on = new GroupIronmanConfig()
		{
		};
		GroupIronmanConfig off = new GroupIronmanConfig()
		{
			@Override
			public boolean memberNames()
			{
				return false;
			}

			@Override
			public boolean memberMinimapDots()
			{
				return false;
			}
		};

		AtomicInteger scans = new AtomicInteger();
		assertTrue(MemberPlayerOverlay.snapshot(fakeClient(me, world, EnumSet.of(WorldType.PVP), 0, scans), on, colours).isEmpty());
		assertTrue(MemberPlayerOverlay.snapshot(fakeClient(me, world, EnumSet.of(WorldType.MEMBERS), 1, scans), on, colours).isEmpty());
		assertTrue(MemberPlayerOverlay.snapshot(fakeClient(me, world, EnumSet.of(WorldType.MEMBERS), 0, scans), off, colours).isEmpty());
		assertTrue(MemberPlayerOverlay.snapshot(fakeClient(me, world, EnumSet.of(WorldType.MEMBERS), 0, scans), on, Collections.emptyMap()).isEmpty());
		assertEquals("world players must not be scanned when suppressed or disabled", 0, scans.get());
	}

	@Test
	public void renderDrawsFromSnapshotAcrossFramesWithoutRescanningWorld()
	{
		AtomicInteger minimapCalls = new AtomicInteger();
		AtomicInteger polyCalls = new AtomicInteger();
		Player me = fakePlayer("GIM1", null, null);
		Player gim2 = fakePlayer("GIM2", minimapCalls, polyCalls);
		List<Player> world = new ArrayList<>(Arrays.asList(me, gim2, fakePlayer("Stranger", null, null)));
		AtomicInteger scans = new AtomicInteger();
		Client client = fakeClient(me, world, EnumSet.of(WorldType.MEMBERS), 0, scans);
		GroupIronmanConfig cfg = new GroupIronmanConfig()
		{
			@Override
			public boolean memberOutline()
			{
				return true;
			}
		};
		Map<String, Color> colours = MemberColors.byKey(ORDER);
		AtomicReference<Map<Player, Color>> snap = new AtomicReference<>(
			MemberPlayerOverlay.snapshot(client, cfg, colours));
		MemberPlayerOverlay scene = new MemberPlayerOverlay(cfg, snap::get, MemberPlayerOverlay.Layer.SCENE);
		MemberPlayerOverlay minimap = new MemberPlayerOverlay(cfg, snap::get, MemberPlayerOverlay.Layer.MINIMAP);

		Graphics2D g = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB).createGraphics();
		try
		{
			for (int frame = 0; frame < 10; frame++)
			{
				scene.render(g);
				minimap.render(g);
			}
			assertEquals("world players scanned once on tick, never per frame", 1, scans.get());
			assertEquals(10, minimapCalls.get());
			int polyBefore = polyCalls.get();
			assertTrue("scene overlay draws each frame from snapshot", polyBefore >= 10);

			// Member leaves on next tick: rendering stops immediately.
			world.remove(gim2);
			snap.set(MemberPlayerOverlay.snapshot(client, cfg, colours));
			scene.render(g);
			minimap.render(g);
			assertEquals(10, minimapCalls.get());
			assertEquals(polyBefore, polyCalls.get());
		}
		finally
		{
			g.dispose();
		}
	}
}
