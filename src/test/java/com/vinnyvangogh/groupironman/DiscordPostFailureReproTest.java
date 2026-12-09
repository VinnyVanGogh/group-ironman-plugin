package com.vinnyvangogh.groupironman;

import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import static com.vinnyvangogh.groupironman.EventFixtures.NOW;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Repro and regression tests for RUNELITE-713: why one member's Discord webhooks fail to post.
 */
public class DiscordPostFailureReproTest
{
	private static final String TOKEN = "SECRET_TOKEN_XYZ_987654321";
	private static final String MAIN = "https://discord.com/api/webhooks/111/" + TOKEN + "main";
	private static final String DROPS = "https://discord.com/api/webhooks/222/" + TOKEN + "drops";

	@Test
	public void threadIdQueryStringAndApiVersionAreValidDiscordWebhooks()
	{
		String threadUrl = "https://discord.com/api/webhooks/123456789012345678/" + TOKEN + "?thread_id=987654321098765432";
		assertTrue("thread_id query string must be accepted", Webhooks.valid(threadUrl));
		assertEquals(threadUrl, Webhooks.clean("  " + threadUrl + "  "));

		String waitUrl = "https://ptb.discord.com/api/webhooks/123456789012345678/" + TOKEN + "?wait=true";
		assertTrue("wait query param must be accepted", Webhooks.valid(waitUrl));

		String bothParams = threadUrl + "&wait=true";
		assertTrue("combined thread_id and wait query params must be accepted", Webhooks.valid(bothParams));

		String versioned = "https://discord.com/api/v10/webhooks/123456789012345678/" + TOKEN;
		assertTrue("versioned /api/v10/webhooks path must be accepted", Webhooks.valid(versioned));

		String upper = "HTTPS://Discord.com/api/webhooks/123456789012345678/" + TOKEN;
		assertTrue("uppercase scheme and host must be accepted", Webhooks.valid(upper));

		// Non-Discord hosts, trailing &, empty query and arbitrary query params stay rejected.
		assertFalse(Webhooks.valid("https://discord.com.evil.example/api/webhooks/1/tok?thread_id=123"));
		assertFalse(Webhooks.valid("https://discord.com/api/webhooks/1/tok?thread_id=notanumber"));
		assertFalse(Webhooks.valid("https://discord.com/api/webhooks/1/tok?evil=1"));
		assertFalse(Webhooks.valid("https://discord.com/api/webhooks/1/tok?wait=true&"));
		assertFalse(Webhooks.valid("https://discord.com/api/webhooks/1/tok?"));
	}

	@Test
	public void angleBracketsAndUnicodeWhitespaceAreCleaned()
	{
		assertTrue("angle-bracketed URL from Discord chat", Webhooks.valid("<" + MAIN + ">"));
		assertEquals(MAIN, Webhooks.clean("<" + MAIN + ">"));

		String dirty = "\u001F\uFEFF\u200B" + MAIN + "\u00A0\u001C";
		assertTrue("ASCII control, BOM, zero-width space and NBSP around URL", Webhooks.valid(dirty));
		assertEquals(MAIN, Webhooks.clean(dirty));
	}

	@Test
	public void invalidOwnWebhookBoxDoesNotBlockLeaderSharedWebhook()
	{
		Map<Webhook, Webhooks.Setting> leaderMap = new EnumMap<>(Webhook.class);
		leaderMap.put(Webhook.MAIN, new Webhooks.Setting(MAIN, DiscordPosterName.WEBHOOK, ""));
		leaderMap.put(Webhook.DROPS, new Webhooks.Setting(DROPS, DiscordPosterName.WEBHOOK, ""));
		GroupWebhooks shared = GroupWebhooks.next(null, "testgroup", true, new Webhooks(leaderMap), "Alex",
			GroupSigner.Identity.create(), NOW);

		Map<Webhook, Webhooks.Setting> memberMap = new EnumMap<>(Webhook.class);
		memberMap.put(Webhook.MAIN, new Webhooks.Setting("0123456789abcdef0123456789abcdef", DiscordPosterName.WEBHOOK, ""));
		memberMap.put(Webhook.DROPS, new Webhooks.Setting("https://discord.com/api/webhooks/", DiscordPosterName.WEBHOOK, ""));
		Webhooks merged = new Webhooks(memberMap).withGroup(shared);

		assertEquals("invalid Main box must fall back to leader's Main", MAIN, merged.url(Webhook.MAIN));
		assertTrue(merged.fromGroup(Webhook.MAIN));
		assertEquals("invalid Drops box must fall back to leader's Drops", DROPS, merged.url(Webhook.DROPS));
		assertTrue(merged.fromGroup(Webhook.DROPS));
	}

	@Test
	public void skipReasonExplainsEveryFailureWithoutLeakingSecrets()
	{
		Map<Webhook, Webhooks.Setting> validMap = new EnumMap<>(Webhook.class);
		validMap.put(Webhook.MAIN, new Webhooks.Setting(MAIN, DiscordPosterName.WEBHOOK, ""));
		Webhooks validHooks = new Webhooks(validMap);

		Map<Webhook, Webhooks.Setting> badMap = new EnumMap<>(Webhook.class);
		badMap.put(Webhook.DROPS, new Webhooks.Setting("https://bad.example/" + TOKEN, DiscordPosterName.WEBHOOK, ""));
		Webhooks badHooks = new Webhooks(badMap);

		// Hypothesis (a): Discord Runner not installed, while group shares webhooks or legacy discordEnabled was set.
		String noRunner = DiscordRunner.skipReason(false, false, false, validHooks, GroupEvent.Type.DROP);
		assertNotNull(noRunner);
		assertTrue(noRunner, noRunner.contains("Discord Runner"));
		assertFalse("must never leak token", noRunner.contains(TOKEN));
		assertFalse("must never leak URL", noRunner.contains("https://"));

		String legacyNoRunner = DiscordRunner.skipReason(false, false, true, Webhooks.NONE, GroupEvent.Type.DROP);
		assertNotNull(legacyNoRunner);
		assertTrue(legacyNoRunner, legacyNoRunner.contains("Discord Runner"));

		// Discord Runner not installed and no webhooks or legacy Discord switch: quiet in chat.
		assertNull(DiscordRunner.skipReason(false, false, false, Webhooks.NONE, GroupEvent.Type.DROP));

		// Runner installed, webhooks present, but 'Post to Discord' switch is off.
		String postingOff = DiscordRunner.skipReason(true, false, false, validHooks, GroupEvent.Type.DROP);
		assertNotNull(postingOff);
		assertTrue(postingOff, postingOff.contains("Post to Discord"));
		assertFalse(postingOff.contains(TOKEN));

		// Runner installed, posting off, and no webhooks set: quiet (not configured for Discord).
		assertNull(DiscordRunner.skipReason(true, false, false, Webhooks.NONE, GroupEvent.Type.DROP));

		// Runner posting on, but no valid category or main webhook (e.g. bad URL).
		String noWebhook = DiscordRunner.skipReason(true, true, false, badHooks, GroupEvent.Type.DROP);
		assertNotNull(noWebhook);
		assertTrue(noWebhook, noWebhook.contains(Webhook.DROPS.label));
		assertFalse("must never leak bad URL token", noWebhook.contains(TOKEN));
		assertFalse("must never leak URL", noWebhook.contains("https://"));

		// Valid setup: no skip reason.
		assertNull(DiscordRunner.skipReason(true, true, false, validHooks, GroupEvent.Type.DROP));
	}

	@Test
	public void governanceChangeReloadsEventEngineConfig()
	{
		GroupService service = new GroupService();
		AtomicInteger reloads = new AtomicInteger();
		service.events(new GroupEventEngine()
		{
			@Override
			void reloadConfig()
			{
				reloads.incrementAndGet();
			}
		});
		service.governanceChanged();
		assertEquals("governance load or update must reload GroupEventEngine settings", 1, reloads.get());
	}
}
