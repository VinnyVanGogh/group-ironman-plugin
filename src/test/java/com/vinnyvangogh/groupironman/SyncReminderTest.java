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
import net.runelite.client.config.ConfigItem;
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
	public void bannerRowAndChatSayShiftRightClickAndNeverPlainRightClick() throws Exception
	{
		assertEquals("Shift + right-click > " + SyncReminder.JOIN, SyncReminder.HINT);
		assertTrue("banner row mentions Shift", SyncReminder.HINT.contains("Shift"));
		assertTrue("chat reminder mentions Shift", SyncReminder.CHAT.contains("Shift"));

		String dismissDesc = GroupIronmanConfig.class.getMethod("overlayDismissKey")
			.getAnnotation(ConfigItem.class).description();
		assertTrue("dismiss config description mentions Shift", dismissDesc.contains("Shift"));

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
		String pluginSrc = new String(Files.readAllBytes(MAIN.resolve("GroupIronmanPlugin.java")),
			StandardCharsets.UTF_8);
		assertTrue(pluginSrc.contains("onOverlayMenuClicked"));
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
