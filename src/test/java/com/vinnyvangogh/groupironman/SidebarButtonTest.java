package com.vinnyvangogh.groupironman;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import net.runelite.client.events.OverlayMenuClicked;
import net.runelite.client.plugins.config.ConfigPlugin;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * The sidebar button is there for as long as the plugin is on, whatever the
 * switches say (Board 2026-11-13: a friend with every switch off saw no panel
 * and thought the plugin was broken).
 */
public class SidebarButtonTest
{
	/** Toggling switches arrives as ConfigChanged; the plugin's handler must never touch the toolbar. */
	@Test
	public void configChangesNeverTouchTheToolbar() throws IOException
	{
		String plugin = new String(Files.readAllBytes(
			Paths.get("src/main/java/com/vinnyvangogh/groupironman/GroupIronmanPlugin.java")), StandardCharsets.UTF_8);
		int start = plugin.indexOf("protected void startUp(");
		int stop = plugin.indexOf("protected void shutDown(");
		assertTrue("added once, on startUp", within(plugin, "addNavigation(", start));
		assertTrue("removed once, on shutDown", within(plugin, "removeNavigation(", stop));
		int handler = plugin.indexOf("public void onConfigChanged(");
		assertTrue(handler > 0);
		int end = plugin.indexOf("\n\t}\n", handler);
		String body = plugin.substring(handler, end);
		assertFalse(body, body.contains("Navigation"));
		assertFalse(plugin, plugin.contains("updateNavButton"));
	}

	/** {@code call} is made once in {@code source}, in the method that starts at {@code method}. */
	private static boolean within(String source, String call, int method)
	{
		int at = source.indexOf(call);
		return method >= 0 && at > method && at < source.indexOf("\n\t}\n", method) && at == source.lastIndexOf(call);
	}

	/**
	 * "Open settings" posts the same event an overlay's "Configure" entry does; RuneLite's
	 * ConfigPlugin handles it by opening that plugin's settings. Guard that the receiver
	 * still exists in the client we build against.
	 */
	@Test
	public void configPluginStillOpensSettingsFromOverlayMenuClicked() throws Exception
	{
		Method m = ConfigPlugin.class.getDeclaredMethod("onOverlayMenuClicked", OverlayMenuClicked.class);
		assertEquals(void.class, m.getReturnType());
	}
}
