package com.vinnyvangogh.groupironman;

import com.vinnyvangogh.testkit.ui.SwingDriver;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javax.swing.JComboBox;
import javax.swing.JPanel;
import javax.swing.JTextField;
import net.runelite.client.game.SkillIconManager;
import net.runelite.http.api.item.ItemPrice;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** The Compare tab as the player uses it: what each pill shows, a typed player, and an item's ranking. */
public class CompareTabTest
{
	private static final int WIDTH = 209;

	/** Answers when the test says so. */
	private static final class Recorder implements CompareTab.Actions
	{
		final List<String> calls = new ArrayList<>();
		Consumer<GroupCompare.Figures> lookedUp;
		Consumer<List<ItemPrice>> found;
		Consumer<List<String>> ranked;

		@Override
		public void lookUp(String name, Consumer<GroupCompare.Figures> done)
		{
			calls.add("lookUp " + name);
			lookedUp = done;
		}

		@Override
		public void searchItems(String query, Consumer<List<ItemPrice>> done)
		{
			calls.add("search " + query);
			found = done;
		}

		@Override
		public void benefit(int itemId, Consumer<List<String>> done)
		{
			calls.add("benefit " + itemId);
			ranked = done;
		}
	}

	private final Recorder actions = new Recorder();
	private final JPanel tab = new GroupIronmanPanel.Column();
	private final CompareTab compare = new CompareTab(actions, new SkillIconManager());
	private final SwingDriver ui = new SwingDriver(tab);

	private static GroupCompare.Figures fig(String name, int agility, Map<String, Integer> scores)
	{
		Map<String, Integer> levels = new HashMap<>();
		levels.put("Agility", agility);
		return new GroupCompare.Figures(name, levels, PersonalBests.of(Collections.singletonMap("Zulrah", 60.0 + agility)),
			-1, scores);
	}

	private void draw(GroupCompare.Figures... figures)
	{
		Map<String, Map<String, Double>> banked = new HashMap<>();
		banked.put("Me", Collections.singletonMap("Agility", 100.0));
		tab.removeAll();
		compare.draw(tab, new CompareTab.View("Me", Arrays.asList(figures), banked,
			Collections.singletonMap("Agility", 1000.0)));
		ui.layout(WIDTH);
	}

	private void drawGroup()
	{
		draw(fig("Me", 40, Collections.singletonMap("Zulrah", 1200)), fig("Alex", 70, Collections.singletonMap("Zulrah", 3)));
	}

	private void click(String text)
	{
		ui.click(ui.button(text));
		ui.layout(WIDTH);
	}

	private List<String> picked()
	{
		List<String> out = new ArrayList<>();
		ui.all(JComboBox.class).forEach(b -> out.add((String) b.getSelectedItem()));
		return out;
	}

	private void typeAndPress(String text, String button)
	{
		ui.type(ui.all(JTextField.class).get(0), text);
		click(button);
	}

	/** What the tab does with an answer runs on the Swing thread, after this returns. */
	private static void onEdt(Runnable r)
	{
		SwingDriver.onEdt(r);
		SwingDriver.onEdt(() ->
		{
		});
	}

	@Test
	public void withNobodySharingItSaysSo()
	{
		onEdt(() ->
		{
			draw();
			ui.assertShows("Nothing to compare yet");
		});
	}

	@Test
	public void theLeaderboardRanksTheGroupOnTheSkillAndTheCount()
	{
		onEdt(() ->
		{
			drawGroup();
			List<String> shown = ui.texts();
			assertTrue(shown.toString(), shown.indexOf("Alex") < shown.lastIndexOf("Me (you)"));
			assertTrue("the leader's 70 tops the tile", shown.contains("70"));
			click("Bossing");
			ui.assertShows("Tap a row");
			ui.assertShows("1,200");
			ui.click(ui.label("Zulrah").getParent());
			ui.layout(WIDTH);
			ui.assertShows("Me (you)");
			click("Minigames");
			ui.assertShows("Nobody here is ranked in Minigames");
		});
	}

	@Test
	public void unreadHiscoresAreSaidAndNotShownAsZero()
	{
		onEdt(() ->
		{
			draw(fig("Me", 40, null));
			click("Bossing");
			ui.assertShows("Hiscore counts are not loaded yet");
		});
	}

	@Test
	public void compareStartsWithYouAndAnotherMemberAndShowsBossBests()
	{
		onEdt(() ->
		{
			drawGroup();
			click("Compare");
			assertEquals(Arrays.asList("Me", "Alex"), picked());
			click("Bossing");
			ui.assertShows("Zulrah 1:40.0 / 2:10.0 Me");
		});
	}

	@Test
	public void aTypedPlayerIsLookedUpAndPicked()
	{
		onEdt(() ->
		{
			drawGroup();
			click("Compare");
			typeAndPress(" Zezima ", "Look up");
			assertEquals(Collections.singletonList("lookUp Zezima"), actions.calls);
			ui.assertShows("Looking Zezima up");
			actions.lookedUp.accept(fig("Zezima", 99, Collections.emptyMap()));
		});
		onEdt(() ->
		{
			assertEquals(Arrays.asList("Me", "Zezima"), picked());
			ui.assertShows("99");
			drawGroup();
			assertEquals("a redraw keeps the pick", Arrays.asList("Me", "Zezima"), picked());
			click("Leaderboard");
			ui.assertHides("Zezima");
		});
	}

	@Test
	public void aTypedMemberIsPickedAsTheMember()
	{
		onEdt(() ->
		{
			draw(fig("Me", 40, null), fig("Alex", 70, null), fig("Sam", 50, null));
			click("Compare");
			typeAndPress("sam", "Look up");
			actions.lookedUp.accept(fig("sam", 1, null));
		});
		onEdt(() ->
		{
			assertEquals(Arrays.asList("Me", "Sam"), picked());
			assertEquals("not listed twice", 3, ui.all(JComboBox.class).get(0).getItemCount());
		});
	}

	@Test
	public void aPlayerWhoCannotBeReadIsSaidAndNothingIsAskedForABlankName()
	{
		onEdt(() ->
		{
			drawGroup();
			click("Compare");
			typeAndPress("  ", "Look up");
			ui.assertShows("Type a player name");
			assertTrue(actions.calls.isEmpty());
			typeAndPress("Nobody", "Look up");
			actions.lookedUp.accept(null);
		});
		onEdt(() ->
		{
			ui.assertShows("Could not read Nobody's hiscores");
			assertEquals(Arrays.asList("Me", "Alex"), picked());
		});
	}

	@Test
	public void bankedXpCountsTheStorageOnlyWhileTicked()
	{
		onEdt(() ->
		{
			drawGroup();
			click("Banked XP");
			ui.assertShows("Agility: 1,100 xp");
			click("Count group storage once in the total");
			ui.assertShows("Agility: 100 xp");
			assertFalse(ui.shows("1,100"));
		});
	}

	@Test
	public void anItemIsSearchedPickedAndRanked()
	{
		ItemPrice whip = new ItemPrice();
		whip.setId(4151);
		whip.setName("Abyssal whip");
		onEdt(() ->
		{
			drawGroup();
			click("Item");
			click("Who benefits most?");
			ui.assertShows("Search for an item and pick it");
			typeAndPress("whip", "Search");
			actions.found.accept(Collections.singletonList(whip));
		});
		onEdt(() ->
		{
			click("Who benefits most?");
			assertEquals(Arrays.asList("search whip", "benefit 4151"), actions.calls);
			actions.ranked.accept(Arrays.asList("Abyssal whip, best first:", "Alex: can use it now"));
		});
		onEdt(() -> ui.assertShows("Alex: can use it now"));
	}
}
