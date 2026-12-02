package com.vinnyvangogh.groupironman;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.runelite.client.events.PluginMessage;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * The Group Shopping contract, v2 (docs/contracts/group-shopping-v2.md in Group Shopping): every message GIM sends
 * matches its shared fixture in src/test/resources/contracts/group-shopping-v2, and GIM reads Group Shopping's
 * {@code started}, {@code stopping}, request events and the v1 {@code ready} and {@code bye} of the one-time import.
 */
public class GroupShoppingContractTest
{
	private static final Gson GSON = new GsonBuilder().serializeNulls().create();
	private static final String CACHE = "{\"lists\":[\"{\\\"v\\\":1,\\\"k\\\":\\\"shop\\\",\\\"id\\\":\\\"cox1\\\","
		+ "\\\"n\\\":\\\"cox\\\",\\\"p\\\":\\\"\\\",\\\"pk\\\":[],\\\"m\\\":[\\\"Ember\\\",\\\"Moss\\\"],\\\"i\\\":[385,20],"
		+ "\\\"r\\\":1,\\\"ts\\\":1764000000000,\\\"by\\\":\\\"Moss\\\",\\\"a\\\":\\\"added\\\",\\\"c\\\":1764000000000,"
		+ "\\\"cb\\\":\\\"Moss\\\"}\"],\"reqs\":[],\"claims\":[],\"hist\":[[1764000000000,\"Moss added 'cox' for Ember,"
		+ " Moss\"]],\"qp\":{}}";

	private final List<PluginMessage> sent = new ArrayList<>();
	private final GroupShopping shop = new GroupShopping(o -> sent.add((PluginMessage) o));

	private static JsonObject fixture(String name)
	{
		String path = "/contracts/group-shopping-v2/" + name + ".json";
		try (InputStream in = GroupShoppingContractTest.class.getResourceAsStream(path))
		{
			assertNotNull("missing fixture " + path, in);
			try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8))
			{
				return new JsonParser().parse(r).getAsJsonObject();
			}
		}
		catch (java.io.IOException e)
		{
			throw new AssertionError(e);
		}
	}

	/** {@code items} may be {@code {"id": qty}} or {@code [{"id", "qty"}]}; both mean the same, so compare the map. */
	private static JsonObject normalised(JsonObject data)
	{
		JsonObject out = data.deepCopy();
		JsonElement items = out.get("items");
		if (items != null && items.isJsonArray())
		{
			JsonObject map = new JsonObject();
			for (JsonElement e : (JsonArray) items)
			{
				map.add(e.getAsJsonObject().get("id").getAsString(), e.getAsJsonObject().get("qty"));
			}
			out.add("items", map);
		}
		return out;
	}

	/** {@code override} replaces fields of the fixture's data: the shared hello is Quest Route's, not GIM's. */
	private void matches(String fixture, String name, Map<String, Object> data, String... override)
	{
		shop.send(name, data);
		PluginMessage m = sent.remove(sent.size() - 1);
		JsonObject want = fixture(fixture);
		assertEquals(want.get("namespace").getAsString(), m.getNamespace());
		assertEquals(want.get("name").getAsString(), m.getName());
		JsonObject wantData = normalised(want.getAsJsonObject("data"));
		for (int i = 0; i < override.length; i += 2)
		{
			wantData.addProperty(override[i], override[i + 1]);
		}
		JsonElement got = normalised(GSON.toJsonTree(m.getData()).getAsJsonObject());
		assertEquals("fixture " + fixture + " differs; GIM sends:\n" + GSON.toJson(got), wantData, got);
	}

	/** Group Shopping's message as it would arrive on the bus. */
	private static PluginMessage incoming(String fixture)
	{
		JsonObject f = fixture(fixture);
		Map<String, Object> data = GSON.fromJson(f.get("data"), new TypeToken<Map<String, Object>>()
		{
		}.getType());
		return new PluginMessage(f.get("namespace").getAsString(), f.get("name").getAsString(), data);
	}

	private static Map<Integer, Integer> items(int... idQty)
	{
		Map<Integer, Integer> m = new LinkedHashMap<>();
		for (int i = 0; i < idQty.length; i += 2)
		{
			m.put(idQty[i], idQty[i + 1]);
		}
		return m;
	}

	// ---- Detection ----

	@Test
	public void helloAsksWhetherGroupShoppingIsRunning()
	{
		matches("hello", GroupShopping.HELLO, GroupShopping.hello(), "source", "gim-utilities");
	}

	@Test
	public void aStartedReplyFlipsTheInstalledFlag()
	{
		assertFalse(shop.installed());
		assertEquals(GroupShopping.Inbound.STARTED, shop.receive(incoming("started")));
		assertTrue(shop.installed());
		assertEquals("2.0.0", shop.version());
	}

	@Test
	public void noReplyLeavesItNotInstalledSoTheTabShowsTheHint()
	{
		assertFalse(shop.installed());
		assertTrue(GroupShopping.INSTALL_HINT.startsWith("Install Group Shopping"));
	}

	@Test
	public void stoppingMeansGone()
	{
		shop.receive(incoming("started"));
		assertEquals(GroupShopping.Inbound.STOPPING, shop.receive(incoming("stopping")));
		assertFalse(shop.installed());
	}

	@Test
	public void aListChangedKeepsTheListAndARemovedOneDropsIt()
	{
		assertEquals(GroupShopping.Inbound.LIST_CHANGED, shop.receive(incoming("list-changed")));
		assertEquals(1, shop.lists().size());
		assertEquals("Dragon Slayer I", shop.lists().get(0).name);
		assertEquals(2, shop.lists().get(0).items);
		PluginMessage gone = incoming("list-changed");
		java.util.Map<String, Object> data = new java.util.HashMap<>(gone.getData());
		data.put("removed", true);
		assertEquals(GroupShopping.Inbound.LIST_CHANGED,
			shop.receive(new PluginMessage(gone.getNamespace(), gone.getName(), data)));
		assertTrue(shop.lists().isEmpty());
	}

	@Test
	public void stoppingForgetsTheLists()
	{
		shop.receive(incoming("started"));
		shop.receive(incoming("list-changed"));
		shop.receive(incoming("stopping"));
		assertTrue(shop.lists().isEmpty());
	}

	@Test
	public void aListChangedWithoutAnIdOrFromAnotherSourceIsIgnored()
	{
		PluginMessage m = incoming("list-changed");
		java.util.Map<String, Object> noId = new java.util.HashMap<>(m.getData());
		noId.remove("listId");
		assertEquals(GroupShopping.Inbound.IGNORE, shop.receive(new PluginMessage(m.getNamespace(), m.getName(), noId)));
		java.util.Map<String, Object> other = new java.util.HashMap<>(m.getData());
		other.put("source", "someone-else");
		assertEquals(GroupShopping.Inbound.IGNORE, shop.receive(new PluginMessage(m.getNamespace(), m.getName(), other)));
		assertTrue(shop.lists().isEmpty());
	}

	@Test
	public void gimNeverReadsItsOwnMessagesBackNorTheOldBridgeOnesAsInstalled()
	{
		assertEquals(GroupShopping.Inbound.IGNORE, shop.receive(incoming("hello")));
		assertEquals(GroupShopping.Inbound.IGNORE, shop.receive(incoming("open")));
		assertEquals(GroupShopping.Inbound.IGNORE, shop.receive(incoming("request")));
		assertEquals(GroupShopping.Inbound.IGNORE, shop.receive(incoming("legacy-hello")));
		assertEquals(GroupShopping.Inbound.IGNORE, shop.receive(incoming("legacy-restore")));
		// A v1 ready is the import asking for the lists, never proof that v2 is running.
		assertEquals(GroupShopping.Inbound.IMPORT_DUE, shop.receive(incoming("legacy-ready")));
		assertFalse(shop.installed());
	}

	// ---- Requests out ----

	@Test
	public void openMatchesItsFixture()
	{
		matches("open", GroupShopping.OPEN, GroupShopping.open());
	}

	@Test
	public void addToShoppingListIsAddItems()
	{
		matches("add-items", GroupShopping.ADD_ITEMS, GroupShopping.addItems("gear-8", GroupShopping.GEAR_LIST,
			items(385, 5)));
	}

	@Test
	public void askTheGroupIsARequest()
	{
		matches("request", GroupShopping.REQUEST, GroupShopping.request("ask-1", "Fire cape", items(385, 50)));
	}

	@Test
	public void aBlankRequestNameIsLeftOutForGroupShoppingsOwn()
	{
		assertFalse(GroupShopping.request("ask-2", "  ", items(385, 1)).containsKey("name"));
		assertFalse(GroupShopping.request("ask-2", null, items(385, 1)).containsKey("name"));
	}

	@Test
	public void createListBuildsASoloAndAGroupList()
	{
		matches("create-list-group", GroupShopping.CREATE_LIST, GroupShopping.createList("gear-7", "Raid supplies",
			false, Arrays.asList("Ember", "Moss"), items(385, 20, 3024, 8)));
		matches("create-list-solo", GroupShopping.CREATE_LIST, GroupShopping.createList("qr-1", "Dragon Slayer I",
			true, null, items(1540, 1, 1791, 1, 2347, 1)), "source", "gim-utilities");
	}

	@Test
	public void aLongRefIsCutToWhatGroupShoppingEchoes()
	{
		String ref = String.join("", Collections.nCopies(100, "x"));
		assertEquals(GroupShopping.MAX_REF, ((String) GroupShopping.request(ref, "n", items(1, 1)).get("ref")).length());
	}

	// ---- Request events in ----

	@Test
	public void ownRequestEventsBecomeGroupEvents()
	{
		assertEquals(GroupShopping.Inbound.REQUEST_EVENT, shop.receive(incoming("request-made")));
		PluginMessage made = incoming("request-made");
		GroupEvent e = GroupShopping.event(made.getName(), made.getData(), "Ember", 5L);
		assertNotNull(e);
		assertEquals(GroupEvent.Type.REQUEST, e.type);
		assertEquals("Ember", e.member);
		assertEquals("made a request, 'Fire cape': 50 Shark", RequestBoard.describe(e));

		PluginMessage done = incoming("request-done");
		GroupEvent d = GroupShopping.event(done.getName(), done.getData(), "ember", 5L);
		assertNotNull(d);
		assertEquals("'Fire cape' is done: the group has it all", RequestBoard.describe(d));
	}

	@Test
	public void aClaimIsOwnWhenThisPlayerMadeIt()
	{
		PluginMessage m = incoming("request-claimed");
		assertNull("Moss's claim is not Ember's event", GroupShopping.event(m.getName(), m.getData(), "Ember", 5L));
		Map<String, Object> mine = new LinkedHashMap<>(m.getData());
		mine.put("own", true);
		GroupEvent e = GroupShopping.event(m.getName(), mine, "Moss", 5L);
		assertNotNull(e);
		assertEquals("will get Shark for Ember's 'Fire cape'", RequestBoard.describe(e));
		assertEquals(Collections.singletonMap(385, 1), e.items);
	}

	@Test
	public void aPartyMembersRequestIsNeverMadeIntoOurEvent()
	{
		Map<String, Object> theirs = new LinkedHashMap<>(incoming("request-made").getData());
		theirs.put("own", false);
		assertNull(GroupShopping.event(GroupShopping.REQUEST_MADE, theirs, "Ember", 5L));
		// Claimed own:true but naming another member is still not ours to speak for.
		Map<String, Object> odd = new LinkedHashMap<>(incoming("request-made").getData());
		assertNull(GroupShopping.event(GroupShopping.REQUEST_MADE, odd, "Moss", 5L));
		assertNull(GroupShopping.event(GroupShopping.REQUEST_MADE, odd, "", 5L));
		assertNull(GroupShopping.event("listChanged", odd, "Ember", 5L));
	}

	// ---- The one-time import ----

	@Test
	public void theImportAnswersWithTheOldCacheOrNothing()
	{
		matches("legacy-hello", GroupShopping.LEGACY_HELLO, GroupShopping.legacyHello("1.4.0"));
		matches("legacy-restore", GroupShopping.LEGACY_RESTORE, GroupShopping.restore(CACHE));
		matches("legacy-restore-empty", GroupShopping.LEGACY_RESTORE, GroupShopping.restore(null));
	}

	@Test
	public void theV1ByeEndsTheImport()
	{
		assertEquals(GroupShopping.Inbound.IMPORT_DONE, shop.receive(incoming("legacy-bye")));
		assertFalse(shop.installed());
	}

	@Test
	public void aV2NamedReadyOrByeIsNotTheImport()
	{
		Map<String, Object> data = new LinkedHashMap<>(incoming("started").getData());
		assertEquals(GroupShopping.Inbound.IGNORE, shop.receive(new PluginMessage(GroupShopping.NAMESPACE, "ready",
			data)));
		assertEquals(GroupShopping.Inbound.IGNORE, shop.receive(new PluginMessage(GroupShopping.NAMESPACE, "bye",
			data)));
	}
}
