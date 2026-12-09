package com.vinnyvangogh.groupironman;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.runelite.api.MenuAction;
import net.runelite.client.events.OverlayMenuClicked;
import net.runelite.client.ui.overlay.OverlayMenuEntry;
import org.junit.Test;

public class SyncReminderTest
{
	private static final Path MAIN = Paths.get("src/main/java/com/vinnyvangogh/groupironman");
	private static final Pattern PLAIN_RIGHT_CLICK = Pattern.compile("(?i)(?<!shift \\+ )right-click");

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
	public void bannerIsHiddenUntilShownAndOffersOnlyTheOverlayJoinEntry()
	{
		SyncReminder r = new SyncReminder(null);
		assertFalse(r.shown());
		assertFalse(hasJoin(r));
		r.show(true);
		assertTrue(r.shown());
		assertTrue(hasJoin(r));
		assertEquals(MenuAction.RUNELITE_OVERLAY, r.getMenuEntries().get(0).getMenuAction());
		r.show(true);
		assertEquals(1, r.getMenuEntries().size());
		r.show(false);
		assertFalse(r.shown());
		assertFalse(hasJoin(r));
	}

	@Test
	public void bannerRowAndChatSayShiftRightClickAndNeverPlainRightClick() throws IOException
	{
		assertEquals("Shift + right-click > " + SyncReminder.JOIN, SyncReminder.HINT);
		assertTrue("chat reminder instructs Shift + right-click to join",
			SyncReminder.CHAT.contains("Shift + right-click the banner and pick '" + SyncReminder.JOIN + "'"));

		String configSrc = new String(Files.readAllBytes(MAIN.resolve("GroupIronmanConfig.java")),
			StandardCharsets.UTF_8);
		Matcher descMatcher = Pattern.compile(
			"keyName\\s*=\\s*\"overlayDismissKey\"[^)]*description\\s*=\\s*\"([^\"]+)\"",
			Pattern.DOTALL).matcher(configSrc);
		assertTrue("overlayDismissKey description found in GroupIronmanConfig.java", descMatcher.find());
		String dismissDesc = descMatcher.group(1);
		assertTrue("dismiss config description instructs Shift + right-click to dismiss",
			dismissDesc.contains("Shift + right-click a banner and choose " + EventToastOverlay.DISMISS));

		for (String text : new String[] {SyncReminder.TITLE, SyncReminder.HINT, SyncReminder.CHAT, dismissDesc})
		{
			Matcher m = PLAIN_RIGHT_CLICK.matcher(text);
			assertFalse("banner text must not say plain right-click: " + text, m.find());
		}

		Graphics2D g = new BufferedImage(300, 100, BufferedImage.TYPE_INT_ARGB).createGraphics();
		try
		{
			int innerWidth = OverlayStyle.BANNER_WIDTH - 16;
			assertEquals("hint fits inside BANNER_WIDTH",
				SyncReminder.HINT, OverlayStyle.fit(SyncReminder.HINT, g.getFontMetrics(), innerWidth));
		}
		finally
		{
			g.dispose();
		}
	}

	@Test
	public void noMenuOpenedAddsGameMenuEntries() throws IOException
	{
		List<String> menuOpened = new ArrayList<>();
		List<String> createdEntries = new ArrayList<>();
		try (Stream<Path> s = Files.walk(MAIN))
		{
			for (Path p : s.filter(f -> f.toString().endsWith(".java")).collect(Collectors.toList()))
			{
				String src = new String(Files.readAllBytes(p), StandardCharsets.UTF_8);
				if (src.contains("MenuOpened"))
				{
					menuOpened.add(p.getFileName().toString());
				}
				if (src.contains("createMenuEntry("))
				{
					createdEntries.add(p.getFileName().toString());
				}
			}
		}
		assertEquals("no MenuOpened subscriber in main sources", new ArrayList<String>(), menuOpened);
		assertEquals("no game-menu createMenuEntry in main sources", new ArrayList<String>(), createdEntries);
	}

	@Test
	public void joiningOnlyHappensOnOverlayClickOrPanelClick() throws IOException
	{
		// HUB-READY row 8: party join only ever happens from the panel buttons or the overlay's Shift + right-click.
		int[] joins = {0};
		GroupIronmanPlugin plugin = new GroupIronmanPlugin()
		{
			@Override
			void runOnClientThread(Runnable task)
			{
				task.run();
			}
		};
		SyncReminder reminder = new SyncReminder(plugin);
		reminder.show(true);
		plugin.syncReminder = reminder;
		plugin.group = new GroupService()
		{
			@Override
			void joinGroup()
			{
				joins[0]++;
			}
		};

		OverlayMenuEntry otherEntry = new OverlayMenuEntry(MenuAction.RUNELITE_OVERLAY, "Reset", SyncReminder.TITLE);
		plugin.onOverlayMenuClicked(new OverlayMenuClicked(otherEntry, reminder));
		assertEquals("unrelated menu entry does not join", 0, joins[0]);

		OverlayMenuEntry joinEntry = reminder.getMenuEntries().get(0);
		plugin.onOverlayMenuClicked(new OverlayMenuClicked(joinEntry, new SyncReminder(plugin)));
		assertEquals("click on another overlay does not join", 0, joins[0]);

		plugin.onOverlayMenuClicked(new OverlayMenuClicked(joinEntry, reminder));
		assertEquals("banner Shift + right-click Join invokes group.joinGroup", 1, joins[0]);

		String pluginSrc = new String(Files.readAllBytes(MAIN.resolve("GroupIronmanPlugin.java")),
			StandardCharsets.UTF_8);
		assertFalse(pluginSrc.contains("onMenuOpened"));
		assertFalse(pluginSrc.contains("offersJoinAt"));

		String reminderSrc = new String(Files.readAllBytes(MAIN.resolve("SyncReminder.java")),
			StandardCharsets.UTF_8);
		assertFalse(reminderSrc.contains("offersJoinAt"));
	}

	@Test
	public void drawnOnlyOnceTheShownBannerHasRendered()
	{
		Graphics2D g = new BufferedImage(300, 100, BufferedImage.TYPE_INT_ARGB).createGraphics();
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
