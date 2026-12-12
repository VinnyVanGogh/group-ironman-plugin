package com.vinnyvangogh.groupironman;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.junit.Before;
import org.junit.Test;
import static com.vinnyvangogh.groupironman.EventFixtures.NOW;
import static com.vinnyvangogh.groupironman.EventFixtures.items;
import static com.vinnyvangogh.groupironman.EventFixtures.none;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * The engine's own game-message path: a first untradeable is one line. A collection log slot the player will see
 * replaces the held unique; a slot the engine does not take leaves the unique to show.
 */
public class EngineClogDedupeTest
{
	private static final String SLOT_LINE = "New item added to your collection log: Shark";

	private final List<GroupEvent> feed = new ArrayList<>();
	private GroupEventEngine engine;

	@Before
	public void wire() throws Exception
	{
		GroupService group = new GroupService()
		{
			@Override
			boolean member()
			{
				return true;
			}

			@Override
			String localPlayer()
			{
				return "Alex";
			}

			@Override
			void resolveItems(Collection<Integer> ids)
			{
			}

			@Override
			void logEvent(GroupEvent event)
			{
				feed.add(event);
			}
		};
		@SuppressWarnings("unchecked")
		Map<Integer, String> names = (Map<Integer, String>) field(GroupService.class, "names").get(group);
		names.put(FakeItems.SHARK, "Shark");
		engine = new GroupEventEngine();
		field(GroupEventEngine.class, "group").set(engine, group);
		settings(EventFixtures.settings(none(), none()));
	}

	private void settings(EventSettings settings) throws Exception
	{
		field(GroupEventEngine.class, "settings").set(engine, settings);
	}

	private static Field field(Class<?> type, String name) throws Exception
	{
		Field f = type.getDeclaredField(name);
		f.setAccessible(true);
		return f;
	}

	private GroupEvent heldUnique()
	{
		GroupEvent unique = GroupEvent.of(GroupEvent.Type.UNIQUE, NOW, "Alex").text("Animated armour")
			.items(items(FakeItems.SHARK, 1)).build();
		engine.logDedupe.unique(unique, engineLookup(), NOW);
		return unique;
	}

	private ItemLookup engineLookup()
	{
		try
		{
			return ((GroupService) field(GroupEventEngine.class, "group").get(engine)).lookup;
		}
		catch (Exception e)
		{
			throw new IllegalStateException(e);
		}
	}

	@Test
	public void aShownSlotLineIsTheOnlyLineForAFirstUnique()
	{
		heldUnique();
		engine.gameMessage(SLOT_LINE, NOW + 600);
		assertEquals("the slot line is shown", 1, feed.size());
		assertEquals(GroupEvent.Type.CLOG, feed.get(0).type);
		assertTrue("the held unique is dropped", engine.logDedupe.due(NOW + LogDedupe.WINDOW_MS + 1).isEmpty());
	}

	@Test
	public void aSlotLineThatArrivesFirstStillDropsTheUnique()
	{
		engine.gameMessage(SLOT_LINE, NOW);
		heldUnique();
		assertEquals(1, feed.size());
		assertTrue(engine.logDedupe.due(NOW + LogDedupe.WINDOW_MS + 1).isEmpty());
	}

	@Test
	public void aSlotLineThatIsNotTakenLeavesTheUniqueToShow() throws Exception
	{
		GroupEvent unique = heldUnique();
		settings(EventSettings.OFF);
		engine.gameMessage(SLOT_LINE, NOW + 600);
		assertTrue("no slot line is shown", feed.isEmpty());
		List<GroupEvent> due = engine.logDedupe.due(NOW + LogDedupe.WINDOW_MS);
		assertEquals("the unique is still due, so the player sees it", 1, due.size());
		assertTrue(unique == due.get(0));
	}

	@Test
	public void aRepeatDropWithNoSlotLineIsTheUniqueAlone()
	{
		GroupEvent unique = heldUnique();
		List<GroupEvent> due = engine.logDedupe.due(NOW + LogDedupe.WINDOW_MS);
		assertEquals(1, due.size());
		assertTrue(unique == due.get(0));
		assertTrue(feed.isEmpty());
	}
}
