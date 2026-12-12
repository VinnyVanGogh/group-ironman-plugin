package com.vinnyvangogh.groupironman;

import java.awt.FontMetrics;
import java.awt.Insets;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import javax.swing.AbstractButton;
import javax.swing.JComboBox;
import javax.swing.SwingUtilities;
import org.junit.Test;
import com.vinnyvangogh.testkit.ui.SwingDriver;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Leaving Banks, Storage, Find or Log clears its search and filters unless "Keep filters when switching tabs" is on
 * (Board 2026-11-21), and no pill's text is cut off at the sidebar's width.
 */
public class FilterResetUiTest
{
	private static GimPanelFixture banks()
	{
		return new GimPanelFixture().show(BankFiltersUiTest.scene());
	}

	@Test
	public void leavingBanksClearsTheSearchThePillAndShowAll()
	{
		SwingDriver.onEdt(() ->
		{
			GimPanelFixture f = banks().tab("Banks");
			f.ui.type(f.ui.field("Filter banks"), "shark");
			f.ui.click("Runes");
			f.ui.click("Show all items");
			f.tab("Group").tab("Banks");
			assertEquals("", f.ui.field("Filter banks").getText());
			assertTrue("All is picked again", f.ui.button("All").isSelected());
			assertFalse(f.ui.button("Runes").isSelected());
			assertFalse(f.ui.button("Show all items").isSelected());
			f.ui.assertShows("most valuable shown");
		});
	}

	@Test
	public void leavingStorageClearsTheSearchAndThePill()
	{
		SwingDriver.onEdt(() ->
		{
			GimPanelFixture f = banks().tab("Storage");
			f.ui.type(f.ui.field("Filter storage"), "whip");
			f.ui.click("Melee");
			f.tab("Find").tab("Storage");
			assertEquals("", f.ui.field("Filter storage").getText());
			assertTrue(f.ui.button("All").isSelected());
			assertFalse(f.ui.button("Melee").isSelected());
		});
	}

	@Test
	public void leavingFindClearsTheSearchAndTheDropdowns()
	{
		SwingDriver.onEdt(() ->
		{
			GimPanelFixture f = banks().tab("Find");
			f.ui.click("Runes");
			f.ui.assertShows("Air rune - 900");
			f.tab("Banks").tab("Find");
			f.ui.assertShows("Who has it?");
			f.ui.assertHides("Air rune - 900");
			for (JComboBox<?> box : f.ui.all(JComboBox.class))
			{
				assertEquals("every Find dropdown back on its first choice", 0, box.getSelectedIndex());
			}

			f.ui.type(f.ui.field("Item name"), "whip");
			f.ui.assertShows("Abyssal whip");
			f.tab("Log").tab("Find");
			assertEquals("", f.ui.field("Item name").getText());
			f.ui.assertShows("Who has it?");
		});
	}

	@Test
	public void leavingLogClearsTheSearchChipsAndPickers()
	{
		SwingDriver.onEdt(() ->
		{
			GimPanelFixture f = new GimPanelFixture().show(GimPanelFixture.logScene()).tab("Log");
			f.ui.click("Deaths");
			f.ui.click("On/offline");
			f.ui.assertHides("Herblore");
			f.tab("Group").tab("Log");
			f.ui.assertShows("Herblore");
			assertFalse(f.ui.button("Deaths").isSelected());
			assertFalse(f.ui.button("On/offline").isSelected());
			for (JComboBox<?> box : f.ui.all(JComboBox.class))
			{
				assertEquals("All members and All time again", 0, box.getSelectedIndex());
			}

			f.ui.type(f.ui.field("Search the log"), "slayer");
			f.ui.assertHides("Herblore");
			f.tab("Activities").tab("Log");
			assertEquals("", f.ui.field("Search the log").getText());
			f.ui.assertShows("Herblore");
		});
	}

	@Test
	public void keepFiltersLeavesEveryTabAsItWas()
	{
		SwingDriver.onEdt(() ->
		{
			GimPanelFixture f = banks();
			f.actions.keepFilters = true;
			f.tab("Banks");
			f.ui.click("Runes");
			f.tab("Find");
			f.ui.click("Runes");
			f.ui.type(f.ui.field("Item name"), "air");
			f.tab("Group").tab("Banks");
			assertTrue("Runes still picked", f.ui.button("Runes").isSelected());
			f.ui.assertHides("most valuable shown");
			f.tab("Find");
			assertEquals("air", f.ui.field("Item name").getText());
			f.ui.assertShows("Air rune - 900");
		});
	}

	@Test
	public void clickingTheTabYouAreOnKeepsItsFilters()
	{
		SwingDriver.onEdt(() ->
		{
			GimPanelFixture f = banks().tab("Banks");
			f.ui.click("Runes");
			f.tab("Banks");
			assertTrue(f.ui.button("Runes").isSelected());
		});
	}

	/** Every button on the tabs with pills, the tab bar and header included: its whole text fits at 225px. */
	@Test
	public void noPillTextIsCutOffAtTheSidebarWidth()
	{
		SwingDriver.onEdt(() ->
		{
			GimPanelFixture f = new GimPanelFixture().show(GimPanelFixture.logScene());
			List<String> cut = new ArrayList<>();
			int checked = 0;
			for (String tab : new String[]{"Banks", "Storage", "Find", "Log", "Activities"})
			{
				f.tab(tab);
				for (AbstractButton b : f.ui.all(AbstractButton.class))
				{
					String text = b.getText();
					if (text == null || text.isEmpty() || text.startsWith("<html>"))
					{
						continue;
					}
					checked++;
					String shown = shownText(b);
					if (!shown.equals(text))
					{
						cut.add(tab + ": '" + text + "' shows as '" + shown + "' (" + b.getWidth() + "px)");
					}
				}
			}
			assertTrue("checked the pills", checked > 30);
			assertEquals("cut-off pills", new ArrayList<String>(), cut);
		});
	}

	/** What Swing's button painter draws for {@code b}'s text at its laid-out size: "Runes anyw…" when it is cut. */
	private static String shownText(AbstractButton b)
	{
		Insets in = b.getInsets();
		Rectangle view = new Rectangle(in.left, in.top, b.getWidth() - in.left - in.right,
			b.getHeight() - in.top - in.bottom);
		FontMetrics fm = b.getFontMetrics(b.getFont());
		return SwingUtilities.layoutCompoundLabel(b, fm, b.getText(), b.getIcon(), b.getVerticalAlignment(),
			b.getHorizontalAlignment(), b.getVerticalTextPosition(), b.getHorizontalTextPosition(), view,
			new Rectangle(), new Rectangle(), b.getIconTextGap());
	}
}
