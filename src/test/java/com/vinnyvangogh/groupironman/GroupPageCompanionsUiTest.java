package com.vinnyvangogh.groupironman;

import com.vinnyvangogh.testkit.ui.RuneLiteLook;
import com.vinnyvangogh.testkit.ui.SwingDriver;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import net.runelite.client.game.SpriteManager;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mockito;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** The Group page shows what the companions hold (shopping lists, Bring this, group compare), each with an Open. */
public class GroupPageCompanionsUiTest
{
	@Before
	public void needsTheMockMaker()
	{
		try
		{
			Mockito.mock(SpriteManager.class);
		}
		catch (Throwable t)
		{
			Assume.assumeNoException("Mockito inline mock maker unavailable", t);
		}
	}

	private static GimPanelFixture.Scene scene(boolean shopping, boolean compare)
	{
		GimPanelFixture.Scene s = GimPanelFixture.groupScene();
		s.shoppingInstalled = shopping;
		s.compareInstalled = compare;
		s.gear = new GearTab.View(GimPanelFixture.SELF, 12850, Collections.emptyMap(), Collections.emptyMap(),
			Collections.emptyList(), new FakeItems(), null);
		return s;
	}

	@Test
	public void eachSectionShowsItsCompanionsDataAndOpenButton()
	{
		SwingDriver.onEdt(RuneLiteLook::install);
		SwingDriver.onEdt(() ->
		{
			GimPanelFixture f = new GimPanelFixture();
			GimPanelFixture.Scene s = scene(true, true);
			s.shoppingLists = Arrays.asList(new GroupShopping.ListInfo("Dragon Slayer I", 2),
				new GroupShopping.ListInfo("Herb run", 1));
			f.show(s);
			f.ui.assertShows("Dragon Slayer I (2 items)");
			f.ui.assertShows("Herb run (1 item)");
			f.ui.assertShows("Bring this");
			f.ui.assertShows("Revenant Caves");
			f.ui.assertShows("Group compare");
			f.ui.assertHides(GroupShopping.INSTALL_HINT);
			f.ui.assertHides(PlayerCompare.INSTALL_HINT);
			f.ui.click(f.ui.button("Open Group Shopping"));
			assertEquals("openShopping", f.actions.calls.get(f.actions.calls.size() - 1));
			f.ui.click(f.ui.button("Open group compare"));
			assertEquals("openCompare", f.actions.calls.get(f.actions.calls.size() - 1));
		});
	}

	@Test
	public void startedWithNoListsSaysSo()
	{
		SwingDriver.onEdt(RuneLiteLook::install);
		SwingDriver.onEdt(() ->
		{
			GimPanelFixture f = new GimPanelFixture();
			f.show(scene(true, true));
			f.ui.assertShows("No active lists.");
		});
	}

	@Test
	public void openGearTabSwitchesToTheGearTab()
	{
		SwingDriver.onEdt(RuneLiteLook::install);
		SwingDriver.onEdt(() ->
		{
			GimPanelFixture f = new GimPanelFixture();
			f.show(scene(true, true));
			f.ui.click(f.ui.button("Open Gear tab"));
			f.ui.layout(GimPanelFixture.PANEL_WIDTH);
			// The full tab has the picker's help text the Group page's one line lacks.
			f.ui.assertShows("Picks itself when you enter a boss");
		});
	}

	@Test
	public void withNoCompanionsEachSectionShowsItsInstallHintAndNoButton()
	{
		SwingDriver.onEdt(RuneLiteLook::install);
		SwingDriver.onEdt(() ->
		{
			GimPanelFixture f = new GimPanelFixture();
			f.show(scene(false, false));
			f.ui.assertShows(GroupShopping.INSTALL_HINT);
			f.ui.assertShows(PlayerCompare.INSTALL_HINT);
			f.ui.assertHides("Open Group Shopping");
			f.ui.assertHides("Open group compare");
		});
	}

	@Test
	public void manyListsAreCappedAndTheSectionStaysWithinThePanelWidth()
	{
		SwingDriver.onEdt(RuneLiteLook::install);
		SwingDriver.onEdt(() ->
		{
			GimPanelFixture f = new GimPanelFixture();
			GimPanelFixture.Scene s = scene(true, true);
			List<GroupShopping.ListInfo> lists = new ArrayList<>();
			for (int i = 0; i < 7; i++)
			{
				lists.add(new GroupShopping.ListInfo("A very long shopping list name number " + i
					+ " that would run off the right edge", 3));
			}
			s.shoppingLists = lists;
			f.show(s);
			f.ui.assertShows("and 3 more");
			assertTrue("wider than the panel: " + f.ui.preferred().width,
				f.ui.preferred().width <= GimPanelFixture.PANEL_WIDTH);
		});
	}
}
