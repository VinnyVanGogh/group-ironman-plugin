package com.vinnyvangogh.groupironman;

import com.vinnyvangogh.testkit.ui.RuneLiteLook;
import com.vinnyvangogh.testkit.ui.SwingDriver;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Set;
import javax.swing.JCheckBox;
import net.runelite.client.config.ConfigItem;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeNoException;

/** The sidebar's quick settings: each switch writes the real config key, and a config change redraws it. */
public class QuickSettingsTest
{
	/** The Swing tests below call this first; the two key tests need no look and feel. */
	private static void lookLikeRuneLite()
	{
		try
		{
			SwingDriver.onEdt(RuneLiteLook::install);
		}
		catch (Throwable t)
		{
			// Sandboxed or headless runners cannot load RuneLite's fonts; skip there, run everywhere else.
			assumeNoException("RuneLite look and feel unavailable", t);
		}
	}

	@Test
	public void everySwitchIsARealBooleanConfigKeyAndNoneRepeats()
	{
		Set<String> real = new HashSet<>();
		for (Method m : GroupIronmanConfig.class.getMethods())
		{
			ConfigItem item = m.getAnnotation(ConfigItem.class);
			if (item != null && m.getReturnType() == boolean.class)
			{
				real.add(item.keyName());
			}
		}
		Set<String> seen = new HashSet<>();
		for (QuickSettings.Item item : QuickSettings.ITEMS)
		{
			assertTrue(item.key + " is not a boolean setting", real.contains(item.key));
			assertTrue(item.key + " listed twice", seen.add(item.key));
		}
		int n = QuickSettings.ITEMS.size();
		assertTrue("6 to 10 switches, not " + n, n >= 6 && n <= 10);
	}

	@Test
	public void readFollowsTheConfigsDefaults()
	{
		boolean[] now = QuickSettings.read(GimPanelFixture.DEFAULTS);
		assertEquals(QuickSettings.ITEMS.size(), now.length);
		for (int i = 0; i < now.length; i++)
		{
			assertEquals(QuickSettings.ITEMS.get(i).key, QuickSettings.ITEMS.get(i).read.test(GimPanelFixture.DEFAULTS),
				now[i]);
		}
	}

	@Test
	public void startsCollapsedAndOpensOnClick()
	{
		lookLikeRuneLite();
		SwingDriver.onEdt(() ->
		{
			GimPanelFixture f = new GimPanelFixture().show(GimPanelFixture.groupScene());
			javax.swing.AbstractButton fold = f.ui.button(QuickSettings.TITLE);
			assertTrue("closed card shows a drawn arrow", fold.getIcon() instanceof GroupIronmanPanel.Arrow);
			assertFalse(((GroupIronmanPanel.Arrow) fold.getIcon()).open);
			assertEquals("no glyph characters in the text", QuickSettings.TITLE, fold.getText());
			f.ui.assertHides("Group box");
			f.ui.assertHides(QuickSettings.ALL);

			f.ui.click(fold);
			f.ui.layout(GimPanelFixture.PANEL_WIDTH);
			assertTrue(((GroupIronmanPanel.Arrow) f.ui.button(QuickSettings.TITLE).getIcon()).open);
			f.ui.assertShows("Group box");
			f.ui.assertShows(QuickSettings.ALL);
		});
	}

	private static GimPanelFixture openQuickSettings()
	{
		GimPanelFixture f = new GimPanelFixture().show(GimPanelFixture.groupScene());
		f.ui.click(QuickSettings.TITLE);
		f.ui.layout(GimPanelFixture.PANEL_WIDTH);
		f.ui.assertShows("Group box");
		return f;
	}

	@Test
	public void collapsesAgainAfterLeavingAndReturningToGroupTab()
	{
		lookLikeRuneLite();
		SwingDriver.onEdt(() ->
		{
			GimPanelFixture f = openQuickSettings();
			f.tab("Banks").tab("Group");
			f.ui.assertHides("Group box");
			assertFalse(((GroupIronmanPanel.Arrow) f.ui.button(QuickSettings.TITLE).getIcon()).open);
		});
	}

	@Test
	public void staysOpenWhenClickingAlreadySelectedGroupTab()
	{
		lookLikeRuneLite();
		SwingDriver.onEdt(() ->
		{
			GimPanelFixture f = openQuickSettings();
			f.tab("Group");
			f.ui.assertShows("Group box");
			assertTrue(((GroupIronmanPanel.Arrow) f.ui.button(QuickSettings.TITLE).getIcon()).open);
		});
	}

	@Test
	public void collapsesAgainWhenPanelIsShownAgain()
	{
		lookLikeRuneLite();
		SwingDriver.onEdt(() ->
		{
			GimPanelFixture f = openQuickSettings();
			f.panel.onActivate();
			f.ui.layout(GimPanelFixture.PANEL_WIDTH);
			f.ui.assertHides("Group box");
			assertFalse(((GroupIronmanPanel.Arrow) f.ui.button(QuickSettings.TITLE).getIcon()).open);
		});
	}

	@Test
	public void clickingASwitchWritesItsKey()
	{
		lookLikeRuneLite();
		SwingDriver.onEdt(() ->
		{
			GimPanelFixture f = new GimPanelFixture().show(GimPanelFixture.groupScene());
			f.ui.click(QuickSettings.TITLE);
			f.ui.layout(GimPanelFixture.PANEL_WIDTH);
			f.ui.click(f.ui.button("Group box"));
			assertEquals("setQuick:overlayGroupBox=true", f.actions.calls.get(0));
			f.ui.click(f.ui.button("Group box"));
			assertEquals("setQuick:overlayGroupBox=false", f.actions.calls.get(1));
		});
	}

	@Test
	public void aConfigChangeUpdatesTheSwitches()
	{
		lookLikeRuneLite();
		SwingDriver.onEdt(() ->
		{
			GimPanelFixture f = new GimPanelFixture();
			GimPanelFixture.Scene scene = GimPanelFixture.groupScene();
			f.show(scene);
			f.ui.click(QuickSettings.TITLE);
			f.ui.layout(GimPanelFixture.PANEL_WIDTH);
			assertFalse(((JCheckBox) f.ui.button("Group box")).isSelected());
			// RuneLite's settings list changed the key: the plugin redraws with the new value.
			f.actions.setQuick("overlayGroupBox", true);
			f.show(scene);
			assertTrue(((JCheckBox) f.ui.button("Group box")).isSelected());
		});
	}

	@Test
	public void allSettingsOpensRuneLitesPageAndTheCardFolds()
	{
		lookLikeRuneLite();
		SwingDriver.onEdt(() ->
		{
			GimPanelFixture f = new GimPanelFixture().show(GimPanelFixture.groupScene());
			f.ui.click(QuickSettings.TITLE);
			f.ui.layout(GimPanelFixture.PANEL_WIDTH);
			f.ui.click(QuickSettings.ALL);
			assertEquals("openSettings", f.actions.calls.get(0));
			javax.swing.AbstractButton fold = f.ui.button(QuickSettings.TITLE);
			assertTrue("open card shows a drawn arrow", fold.getIcon() instanceof GroupIronmanPanel.Arrow);
			assertTrue(((GroupIronmanPanel.Arrow) fold.getIcon()).open);
			assertEquals("no glyph characters in the text", QuickSettings.TITLE, fold.getText());
			f.ui.click(fold);
			f.ui.layout(GimPanelFixture.PANEL_WIDTH);
			f.ui.assertHides("Group box");
		});
	}
}
