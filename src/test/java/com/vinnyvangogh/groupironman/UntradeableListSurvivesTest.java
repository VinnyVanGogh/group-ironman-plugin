package com.vinnyvangogh.groupironman;

import com.google.gson.Gson;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ScheduledExecutorService;
import net.runelite.api.Client;
import net.runelite.client.Notifier;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.game.ItemManager;
import net.runelite.client.hiscore.HiscoreClient;
import net.runelite.client.party.PartyService;
import net.runelite.client.eventbus.EventBus;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mockito;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * "The list keeps resetting". The plugin's own code runs against a ConfigManager that stores what is written and
 * records every call: a saved Untradeables-to-ignore list is still there after the plugin shuts down and starts again,
 * after the group's settings change, and no call in between writes or unsets that key.
 *
 * <p>Not covered here, because RuneLite's own ConfigManager and profile code cannot run in a unit test: that the
 * real ConfigManager writes the file, and a RuneLite profile switch (which swaps the whole config file).
 */
public class UntradeableListSurvivesTest
{
	private static final String KEY = "eventUntradeableIgnore";
	private static final String SAVED = "token, Warrior, Clue scroll";

	private final Map<String, String> stored = new HashMap<>();
	private final List<String> writes = new ArrayList<>();
	private GroupService service;

	@Before
	public void wire() throws Exception
	{
		try
		{
			Mockito.mock(Client.class);
		}
		catch (Throwable t)
		{
			Assume.assumeNoException("Mockito inline mock maker unavailable", t);
		}
		ConfigManager configManager = Mockito.mock(ConfigManager.class, invocation ->
		{
			String name = invocation.getMethod().getName();
			Object[] args = invocation.getArguments();
			if (name.equals("setConfiguration") || name.equals("unsetConfiguration"))
			{
				writes.add(name + " " + args[1]);
				if (name.equals("setConfiguration"))
				{
					stored.put(String.valueOf(args[1]), String.valueOf(args[2]));
				}
				else
				{
					stored.remove(String.valueOf(args[1]));
				}
				return null;
			}
			return name.equals("getConfiguration") && args.length == 2 ? stored.get(String.valueOf(args[1])) : null;
		});
		GroupIronmanConfig config = new GroupIronmanConfig()
		{
			@Override
			public String eventUntradeableIgnore()
			{
				return stored.getOrDefault(KEY, EventDetect.DEFAULT_UNTRADEABLE_IGNORE);
			}
		};
		service = new GroupService();
		set("client", Mockito.mock(Client.class));
		set("clientThread", Mockito.mock(ClientThread.class));
		set("config", config);
		set("gson", new Gson());
		set("partyService", Mockito.mock(PartyService.class));
		set("itemManager", Mockito.mock(ItemManager.class));
		set("notifier", Mockito.mock(Notifier.class));
		set("chatMessageManager", Mockito.mock(ChatMessageManager.class));
		set("executor", Mockito.mock(ScheduledExecutorService.class));
		set("configManager", configManager);
		set("hiscoreClient", Mockito.mock(HiscoreClient.class));
		set("containers", Mockito.mock(CarriedContainers.class));
		set("eventBus", Mockito.mock(EventBus.class));
	}

	private void set(String name, Object value) throws Exception
	{
		Field f = GroupService.class.getDeclaredField(name);
		f.setAccessible(true);
		f.set(service, value);
	}

	/** One plugin run: start, a settings change and the group's settings sync, then shut down. */
	private void run()
	{
		service.startUp(() ->
		{
		}, () -> null, () ->
		{
		});
		service.reloadConfig();
		service.governanceChanged();
		service.shutDown();
	}

	private boolean ignoresWarriorToken()
	{
		return EventDetect.ignoredByList("Warrior guild token",
			stored.getOrDefault(KEY, EventDetect.DEFAULT_UNTRADEABLE_IGNORE));
	}

	@Test
	public void aSavedListSurvivesRestartsAndGroupSettingChanges()
	{
		assertFalse("the default list does not ignore tokens", ignoresWarriorToken());
		// The player types the list into the setting.
		stored.put(KEY, SAVED);
		writes.clear();
		assertTrue(ignoresWarriorToken());

		run();
		run();

		assertEquals("the list is what the player saved", SAVED, stored.get(KEY));
		assertTrue("and still ignores the Warrior guild token", ignoresWarriorToken());
		assertFalse("no call wrote or unset the key: " + writes, writes.stream().anyMatch(w -> w.endsWith(" " + KEY)));
	}

	@Test
	public void theSettingIsItsOwnKeyInThePluginsGroup() throws Exception
	{
		assertEquals(KEY, GroupIronmanConfig.class.getMethod(KEY)
			.getAnnotation(net.runelite.client.config.ConfigItem.class).keyName());
	}
}
