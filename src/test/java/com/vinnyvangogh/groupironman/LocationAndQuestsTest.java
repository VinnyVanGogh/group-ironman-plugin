package com.vinnyvangogh.groupironman;

import com.google.gson.Gson;
import com.vinnyvangogh.testkit.ui.RuneLiteLook;
import com.vinnyvangogh.testkit.ui.SwingDriver;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.swing.JComponent;
import org.junit.Test;
import static com.vinnyvangogh.groupironman.GimPanelFixture.MOSS;
import static com.vinnyvangogh.groupironman.GimPanelFixture.SELF;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** RUNELITE-527: the Location and Quests tabs, and the quest and diary orbs that open the latter. */
public class LocationAndQuestsTest
{
	private static final Gson GSON = new Gson();
	private static final long NOW = 1_000_000_000L;
	private static final RegionNames REGIONS = GimPanelFixture.REGIONS;

	private static MemberStats at(int world, int x, int y, int plane)
	{
		return new MemberStats(Collections.emptyMap(), 100, 100, world, 0, x, y, plane);
	}

	private static List<LocationRows.Row> rows(Map<String, MemberStats> stats, Map<String, Long> heard)
	{
		return LocationRows.rows(Arrays.asList("Me", "Far", "Near", "Hidden", "Away"), stats, heard,
			name -> NOW - 65 * 60_000L, REGIONS, "Me", NOW);
	}

	// ---- Location ----

	@Test
	public void youFirstThenNearestOnlineThenHiddenThenOffline()
	{
		Map<String, MemberStats> stats = new HashMap<>();
		stats.put("Me", at(302, 3200, 3200, 0));
		stats.put("Far", at(302, 3300, 3200, 0));
		stats.put("Near", at(330, 3205, 3190, 0));
		stats.put("Hidden", at(330, 0, 0, 0));
		stats.put("Away", at(302, 3201, 3201, 0));
		Map<String, Long> heard = new HashMap<>();
		heard.put("Far", NOW);
		heard.put("Near", NOW);
		heard.put("Hidden", NOW);
		// "Away" is nearest but offline: listed last.
		List<LocationRows.Row> rows = rows(stats, heard);
		String[] order = rows.stream().map(r -> r.name).toArray(String[]::new);
		assertArrayEquals(new String[]{"Me", "Near", "Far", "Hidden", "Away"}, order);
		assertEquals(10, rows.get(1).distance);
		assertEquals(100, rows.get(2).distance);
	}

	@Test
	public void aMemberWhoSharesNoPositionIsHiddenWithNothingGuessed()
	{
		Map<String, MemberStats> stats = new HashMap<>();
		stats.put("Me", at(302, 3200, 3200, 0));
		stats.put("Hidden", new MemberStats(Collections.emptyMap(), 100, 100, 330, 12850));
		Map<String, Long> heard = Collections.singletonMap("Hidden", NOW);
		LocationRows.Row hidden = rows(stats, heard).stream().filter(r -> r.name.equals("Hidden")).findFirst()
			.orElseThrow(AssertionError::new);
		assertTrue(hidden.hidden);
		assertFalse(hidden.hasPosition());
		assertEquals("", hidden.area);
		assertEquals(-1, hidden.distance);
		assertEquals("W330 · Location hidden · online 1h 5m", LocationTab.line(hidden, NOW));
	}

	@Test
	public void anotherPlaneOrNoOwnPositionHasNoDistance()
	{
		assertEquals(-1, LocationRows.distance(at(1, 3200, 3200, 0), at(1, 3200, 3200, 1)));
		assertEquals(-1, LocationRows.distance(null, at(1, 3200, 3200, 0)));
		assertEquals(-1, LocationRows.distance(at(1, 0, 0, 0), at(1, 3200, 3200, 0)));
		assertEquals(7, LocationRows.distance(at(1, 3200, 3200, 0), at(1, 3193, 3203, 0)));
	}

	@Test
	public void onlineSinceRestartsOnlyAfterAGap()
	{
		GroupRoster roster = new GroupRoster();
		roster.heard("A", NOW);
		roster.heard("A", NOW + 60_000L);
		assertEquals(NOW, roster.onlineSince("A"));
		long back = NOW + 60_000L + 60 * 60_000L;
		roster.heard("A", back);
		assertEquals(back, roster.onlineSince("A"));
		assertEquals(0, roster.onlineSince("Nobody"));
	}

	@Test
	public void offlineRowsSayOnlyOffline()
	{
		LocationRows.Row r = new LocationRows.Row("A", false, false, false, 302, "Lumbridge", 4, NOW, 1, 1, 0);
		assertEquals("Offline", LocationTab.line(r, NOW));
		assertEquals("45s", LocationTab.span(45_000));
		assertEquals("12m", LocationTab.span(12 * 60_000L));
	}

	// ---- Quests ----

	private static ProgressView progress()
	{
		MemberProgressBook book = new MemberProgressBook(GSON, s -> { });
		book.receive("Moss", MemberProgressCodec.encode(GSON, AchievementState.of(12,
			Arrays.asList("Cook's Assistant", "Dragon Slayer I"), Collections.singletonList("Monkey Madness I"),
			Collections.singletonMap("Ardougne", 0b0011)).withTasks(420, 3, 512, 1568)));
		// An older client: quests and diaries, no combat task or collection log fields.
		book.receive("Wren", "{\"v\":1,\"k\":\"ach\",\"qp\":4,\"f\":[\"Cook's Assistant\"],\"s\":[],"
			+ "\"d\":{\"Ardougne\":15,\"Varrock\":1}}");
		return ProgressView.of(book, "Me", null, null);
	}

	private static final List<String> MEMBERS = Arrays.asList("Me", "Moss", "Wren");
	private static final List<String> QUESTS = Arrays.asList("Cook's Assistant", "Dragon Slayer I",
		"Monkey Madness I");

	@Test
	public void questGridReadsEachMemberAndUnknownForOneWhoSharedNothing()
	{
		List<QuestBoard.Row> rows = QuestBoard.quests(progress(), MEMBERS, QUESTS, "", false);
		assertEquals(3, rows.size());
		assertArrayEquals(new int[]{QuestBoard.UNKNOWN, QuestBoard.DONE, QuestBoard.DONE}, rows.get(0).values);
		assertArrayEquals(new int[]{QuestBoard.UNKNOWN, QuestBoard.STARTED, QuestBoard.NOT_STARTED},
			rows.get(2).values);
		assertEquals(Arrays.asList("Moss", "Wren"), rows.get(2).missing(MEMBERS, QuestBoard.DONE));
	}

	@Test
	public void missingOnlyAndSearchNarrowTheGrid()
	{
		List<QuestBoard.Row> missing = QuestBoard.quests(progress(), MEMBERS, QUESTS, "", true);
		assertEquals(2, missing.size());
		assertEquals("Dragon Slayer I", missing.get(0).label);
		List<QuestBoard.Row> found = QuestBoard.quests(progress(), MEMBERS, QUESTS, "  monkey ", false);
		assertEquals(1, found.size());
		assertTrue(QuestBoard.quests(progress(), MEMBERS, QUESTS, "zzz", false).isEmpty());
	}

	@Test
	public void diaryGridHasEveryAreaAnyMemberSent()
	{
		List<QuestBoard.Row> rows = QuestBoard.diaries(progress(), MEMBERS, "");
		assertEquals("Ardougne", rows.get(0).label);
		assertArrayEquals(new int[]{QuestBoard.UNKNOWN, 0b0011, 0b1111}, rows.get(0).values);
		assertArrayEquals(new int[]{QuestBoard.UNKNOWN, 0, 1}, rows.get(1).values);
		assertEquals(Collections.singletonList("Moss"), rows.get(0).missing(MEMBERS, AchievementState.TIER_MASK));
	}

	@Test
	public void totalsCountNewSlotsThisWeekAndAnOlderClientIsUnknownNotZero()
	{
		List<GroupEvent> feed = Arrays.asList(GroupEvent.clog(NOW - 60_000L, "Moss", "Dragon pickaxe"),
			GroupEvent.clog(NOW - 8 * 24 * 3_600_000L, "Moss", "Old slot"),
			GroupEvent.clog(NOW - 60_000L, "Wren", "Bones"));
		List<QuestBoard.Totals> t = QuestBoard.totals(progress(), MEMBERS, feed, NOW);
		QuestBoard.Totals moss = t.get(1);
		assertEquals(512, moss.clogSlots);
		assertEquals(1568, moss.clogTotal);
		assertEquals(1, moss.clogNew);
		assertEquals(420, moss.caPoints);
		assertEquals("Hard", moss.caTierName());
		QuestBoard.Totals wren = t.get(2);
		assertEquals(-1, wren.clogSlots);
		assertEquals(-1, wren.caPoints);
		assertEquals("", wren.caTierName());
		assertEquals(1, wren.clogNew);
		assertEquals(-1, t.get(0).clogSlots);
	}

	@Test
	public void combatTierComesFromTheGamesThresholds()
	{
		assertEquals(0, AchievementState.caTier(10, 33, 115, 304, 820, 1465, 2005));
		assertEquals(3, AchievementState.caTier(420, 33, 115, 304, 820, 1465, 2005));
		assertEquals(6, AchievementState.caTier(2005, 33, 115, 304, 820, 1465, 2005));
		// Thresholds not loaded yet: unknown, not "None".
		assertEquals(-1, AchievementState.caTier(420, 0, 0, 0, 0, 0, 0));
	}

	@Test
	public void hostileTaskFiguresAreDroppedNotShown()
	{
		AchievementState a = AchievementState.of(1, null, null, null).withTasks(-5, 99, 9_999_999, 1568);
		assertEquals(-1, a.caPoints());
		assertEquals(-1, a.caTier());
		assertEquals(-1, a.clogSlots());
		assertEquals(1568, a.clogTotal());
		AchievementState back = MemberProgressCodec.decodeAchievements(GSON, MemberProgressCodec.encode(GSON, a));
		assertEquals(a, back);
		assertFalse(MemberProgressCodec.encode(GSON, AchievementState.of(1, null, null, null)).contains("\"cp\""));
	}

	// ---- Panel ----

	private static GimPanelFixture.Scene questScene()
	{
		GimPanelFixture.Scene s = GimPanelFixture.groupScene();
		MemberProgressBook book = new MemberProgressBook(GSON, x -> { });
		book.receive(MOSS, MemberProgressCodec.encode(GSON, AchievementState.of(12,
			Collections.singletonList("Cook's Assistant"), Collections.singletonList("Rune Mysteries"),
			Collections.singletonMap("Ardougne", 0b0011)).withTasks(420, 3, 512, 1568)));
		s.progress = ProgressView.of(book, SELF, null, null);
		return s;
	}

	@Test
	public void twelveTabsInFourRowsOfThree()
	{
		SwingDriver.onEdt(RuneLiteLook::install);
		SwingDriver.onEdt(() ->
		{
			GimPanelFixture f = new GimPanelFixture().show(GimPanelFixture.groupScene());
			for (String tab : new String[]{"Location", "Quests"})
			{
				f.ui.button(tab);
			}
			JComponent bar = (JComponent) f.ui.button("Location").getParent();
			assertEquals(12, bar.getComponentCount());
			assertEquals(3, ((java.awt.GridLayout) bar.getLayout()).getColumns());
		});
	}

	@Test
	public void locationTabListsMembersAndAClickAsksForTheWorldMap()
	{
		SwingDriver.onEdt(RuneLiteLook::install);
		SwingDriver.onEdt(() ->
		{
			GimPanelFixture f = new GimPanelFixture().show(GimPanelFixture.groupScene()).tab("Location");
			f.ui.assertShows(MOSS);
			f.ui.assertShows("W330");
			f.ui.click(f.ui.label(MOSS).getParent());
			assertTrue(f.actions.calls.toString(), f.actions.calls.contains("showOnMap " + MOSS + " 3222,3218,0"));
		});
	}

	@Test
	public void questOrbOpensTheQuestsTabOnThatMember()
	{
		SwingDriver.onEdt(RuneLiteLook::install);
		SwingDriver.onEdt(() ->
		{
			GimPanelFixture f = new GimPanelFixture().show(questScene());
			f.ui.assertHides("Quest points 12");
			JComponent orb = f.ui.find(JComponent.class, c -> c.getToolTipText() != null
				&& c.getToolTipText().startsWith("Quest points 12"), "quest points orb");
			f.ui.click(orb);
			f.ui.layout(GimPanelFixture.PANEL_WIDTH);
			assertTrue(f.ui.button("Quests").isSelected());
			f.ui.assertShows("Cook's Assistant");
			f.ui.click("Combat tasks");
			f.ui.layout(GimPanelFixture.PANEL_WIDTH);
			meter(f, "420 points · Hard");
			f.ui.click("Collection log");
			f.ui.layout(GimPanelFixture.PANEL_WIDTH);
			meter(f, "512/1568");
			f.ui.assertShows("0 new slots this week");
		});
	}

	/** The meters paint their figure; their tooltip carries the same text. */
	private static void meter(GimPanelFixture f, String text)
	{
		f.ui.find(QuestsTab.Meter.class, m -> text.equals(m.label), "meter '" + text + "'");
	}

	@Test
	public void chargesSitOnTheRingsIconInsteadOfALine()
	{
		SwingDriver.onEdt(RuneLiteLook::install);
		SwingDriver.onEdt(() ->
		{
			GimPanelFixture.Scene s = GimPanelFixture.groupScene();
			s.roster.putCarried(MOSS, new GroupCodec.Carried(GimPanelFixture.items(FakeItems.RING_OF_WEALTH_4, 1),
				GimPanelFixture.items(), Collections.emptyList(), Collections.emptyMap(),
				Collections.singletonMap("Ring of wealth", 4)));
			GimPanelFixture f = new GimPanelFixture().show(s);
			f.ui.assertHides("Charges:");
			GroupIronmanPanel.SmallItem ring = f.ui.find(GroupIronmanPanel.SmallItem.class, c -> c.charges == 4,
				"ring with 4 charges");
			assertTrue(ring.getToolTipText(), ring.getToolTipText().endsWith("(4 charges)"));
		});
	}
}
