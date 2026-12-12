package com.vinnyvangogh.groupironman;

import com.vinnyvangogh.testkit.ui.RuneLiteLook;
import com.vinnyvangogh.testkit.ui.SwingDriver;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;
import javax.swing.AbstractButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import org.junit.Assume;
import org.junit.Test;
import static org.junit.Assert.assertTrue;

/**
 * RuneLite's fonts have no fallback: a character they lack is drawn as a box. So every label, button
 * and tooltip text in the panel must be fully displayable by the font the component is drawn in.
 */
public class PanelGlyphCoverageTest
{
	private static final String[] TABS = {"Group", "Banks", "Storage", "Find", "Location", "Quests", "Log",
		"Activities", "Gear", "Compare", "Shopping", "Settings"};

	@Test
	public void noLabelButtonOrTooltipHasACharacterTheRuneLiteFontCannotDraw()
	{
		try
		{
			SwingDriver.onEdt(RuneLiteLook::install);
		}
		catch (Throwable t)
		{
			// Hosts that cannot load RuneLite's bundled font (Font.createFont fails, e.g. a sandbox with no
			// writable temp dir) cannot answer this question at all, so skip rather than report a false failure.
			// Only the look-and-feel install is guarded; any real glyph gap below still fails.
			Assume.assumeNoException("RuneLite font cannot load on this host", t);
		}
		List<String> bad = new ArrayList<>();
		SwingDriver.onEdt(() ->
		{
			GimPanelFixture f = new GimPanelFixture().show(GimPanelFixture.groupScene());
			for (String tab : TABS)
			{
				f.tab(tab);
				if ("Group".equals(tab))
				{
					// Quick settings starts collapsed; open it so its switches are scanned too.
					f.ui.click(QuickSettings.TITLE);
					f.ui.layout(GimPanelFixture.PANEL_WIDTH);
				}
				scan(f, tab, bad);
			}
		});
		assertTrue("text the RuneLite font cannot display:\n" + String.join("\n", bad), bad.isEmpty());
	}

	private static void scan(GimPanelFixture f, String tab, List<String> bad)
	{
		for (JLabel label : f.ui.all(JLabel.class))
		{
			check(tab, label, label.getText(), bad);
			check(tab, label, label.getToolTipText(), bad);
		}
		for (AbstractButton button : f.ui.all(AbstractButton.class))
		{
			check(tab, button, button.getText(), bad);
			check(tab, button, button.getToolTipText(), bad);
		}
	}

	private static void check(String tab, JComponent c, String text, List<String> bad)
	{
		if (text == null || text.isEmpty())
		{
			return;
		}
		Font font = c.getFont();
		int at = font == null ? -1 : font.canDisplayUpTo(text);
		if (at != -1)
		{
			String entry = "[" + tab + "] \"" + text + "\" has U+" + String.format("%04X", text.codePointAt(at))
				+ " at " + at + " (font " + (font == null ? "none" : font.getFontName()) + ")";
			if (!bad.contains(entry))
			{
				bad.add(entry);
			}
		}
	}
}
