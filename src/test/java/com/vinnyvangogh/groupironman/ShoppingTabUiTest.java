package com.vinnyvangogh.groupironman;

import com.vinnyvangogh.testkit.ui.RuneLiteLook;
import com.vinnyvangogh.testkit.ui.SwingDriver;
import net.runelite.client.game.SpriteManager;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mockito;
import static org.junit.Assert.assertEquals;

/** The Shopping tab is a door to Group Shopping: the install hint until it has started, then one open button. */
public class ShoppingTabUiTest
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
			// Hosts that cannot self-attach the inline mock maker (sandboxes) skip these tests instead of failing them.
			Assume.assumeNoException("Mockito inline mock maker unavailable", t);
		}
	}

	@Test
	public void withNoReplyTheTabShowsTheInstallHintAndNoButton()
	{
		SwingDriver.onEdt(RuneLiteLook::install);
		SwingDriver.onEdt(() ->
		{
			GimPanelFixture f = new GimPanelFixture();
			GimPanelFixture.Scene scene = GimPanelFixture.groupScene();
			scene.shoppingInstalled = false;
			f.show(scene).tab("Shopping");
			f.ui.assertShows(GroupShopping.INSTALL_HINT);
			f.ui.assertHides("Open Group Shopping");
		});
	}

	@Test
	public void onceStartedTheTabHasOneOpenButtonAndNoHint()
	{
		SwingDriver.onEdt(RuneLiteLook::install);
		SwingDriver.onEdt(() ->
		{
			GimPanelFixture f = new GimPanelFixture();
			GimPanelFixture.Scene scene = GimPanelFixture.groupScene();
			scene.shoppingInstalled = true;
			f.show(scene).tab("Shopping");
			f.ui.assertHides(GroupShopping.INSTALL_HINT);
			f.ui.assertShows("Open Group Shopping");
		});
	}

	@Test
	public void theOpenButtonAsksGroupShoppingToOpen()
	{
		SwingDriver.onEdt(RuneLiteLook::install);
		SwingDriver.onEdt(() ->
		{
			GimPanelFixture f = new GimPanelFixture();
			GimPanelFixture.Scene scene = GimPanelFixture.groupScene();
			scene.shoppingInstalled = true;
			f.show(scene).tab("Shopping");
			f.ui.click(f.ui.button("Open Group Shopping"));
			assertEquals("openShopping", f.actions.calls.get(f.actions.calls.size() - 1));
		});
	}
}
