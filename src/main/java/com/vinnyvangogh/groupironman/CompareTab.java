package com.vinnyvangogh.groupironman;

import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import lombok.RequiredArgsConstructor;
import net.runelite.api.Skill;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.util.ImageUtil;
import net.runelite.http.api.item.ItemPrice;

/**
 * The panel's Compare tab: the group's Leaderboard (a grid of the real skill icons, tap one to rank the members), two
 * members side by side or a member against any player on the hiscores, what everyone's banked items would give, and
 * "who benefits most" from an item. Everything shown is what members share or the public hiscores; a figure nobody
 * shared reads "?" and is never a loss. Each member keeps one colour ({@link MemberColors}) throughout.
 *
 * <p>The widgets are built once and kept, so a half-typed name or item survives the redraws member stats cause; only
 * the result blocks are rebuilt.
 */
final class CompareTab
{
	private static final Color MUTED = ColorScheme.LIGHT_GRAY_COLOR;
	/** The looked-up player's colour: no member's. */
	private static final Color GUEST = new Color(0xC8, 0xC8, 0xC8);
	/** The longest name the game allows. */
	private static final int MAX_NAME = 12;
	private static final String LEADERBOARD = "Leaderboard";
	private static final String COMPARE = "Compare";
	private static final String BANKED = "Banked XP";
	private static final String ITEM = "Item";

	/** What the tab's buttons do. Callbacks may arrive on another thread. */
	interface Actions
	{
		/** One player's public hiscores; {@code done} gets null when they could not be read. */
		void lookUp(String name, Consumer<GroupCompare.Figures> done);

		/** Items matching typed text, best first. */
		void searchItems(String query, Consumer<List<ItemPrice>> done);

		/** Ranks the group for an item ({@link ItemBenefit#lines}). */
		void benefit(int itemId, Consumer<List<String>> done);
	}

	/** What a redraw reads. */
	@RequiredArgsConstructor
	static final class View
	{
		final String self;
		final List<GroupCompare.Figures> figures;
		/** Banked experience per member (bank plus inventory), and the group storage's, counted once. */
		final Map<String, Map<String, Double>> banked;
		final Map<String, Double> storageBanked;
	}

	private final Actions actions;
	private final SkillIconManager skillIcons;
	private final JPanel root = new GroupIronmanPanel.Column();
	private final JPanel results = new GroupIronmanPanel.Column();
	private final JComboBox<String> memberA = new JComboBox<>();
	private final JComboBox<String> memberB = new JComboBox<>();
	private final JTextField player = new JTextField();
	private final JTextField item = new JTextField();
	private final JComboBox<String> hits = new JComboBox<>();
	private final Map<StatCategory, String> openCount = new EnumMap<>(StatCategory.class);
	private final Map<String, Icon> icons = new HashMap<>();
	private StatCategory category = StatCategory.SKILLING;
	private String stat = Skill.AGILITY.getName();
	private String mode = LEADERBOARD;
	private boolean withStorage = true;
	private boolean fillingMembers;
	private View view;
	private List<String> names = new ArrayList<>();
	/** The last player looked up by name, or null. */
	private GroupCompare.Figures guest;
	private String lookupNote = "";
	/** What {@link #hits} lists, in its order. */
	private List<ItemPrice> found = Collections.emptyList();
	private List<String> benefitLines = Collections.emptyList();

	CompareTab(Actions actions, SkillIconManager skillIcons)
	{
		this.actions = actions;
		this.skillIcons = skillIcons;
		root.add(pills(Arrays.asList(LEADERBOARD, COMPARE, BANKED, ITEM), mode, m -> mode = m));
		root.add(results);
		for (JComboBox<String> box : Arrays.asList(memberA, memberB))
		{
			box.setFont(FontManager.getRunescapeSmallFont());
			box.addActionListener(e ->
			{
				if (!fillingMembers)
				{
					showResults();
				}
			});
		}
	}

	void draw(JPanel tab, View v)
	{
		view = v;
		fillMembers();
		tab.add(root);
		showResults();
	}

	/** Two to a row, one pressed; a click sets it and redraws the results. */
	private JPanel pills(List<String> labels, String pressed, Consumer<String> set)
	{
		JPanel row = new JPanel(new GridLayout(0, 2, 2, 2));
		row.setBorder(new EmptyBorder(0, 0, 4, 0));
		ButtonGroup group = new ButtonGroup();
		for (String label : labels)
		{
			JToggleButton b = Ui.toggle(label, label.equals(pressed), 2);
			b.addActionListener(e ->
			{
				set.accept(label);
				showResults();
			});
			group.add(b);
			row.add(b);
		}
		return row;
	}

	/** The pickers' names: every member, then the looked-up player. Keeps both picks where it can. */
	private void fillMembers()
	{
		List<String> now = new ArrayList<>();
		view.figures.forEach(f -> now.add(f.name));
		if (guest != null)
		{
			now.add(guest.name);
		}
		if (!now.equals(names))
		{
			names = now;
			pick((String) memberA.getSelectedItem(), (String) memberB.getSelectedItem());
		}
	}

	/** Fills both pickers and picks {@code a} and {@code b}, or this player and the first other member instead. */
	private void pick(String a, String b)
	{
		fillingMembers = true;
		memberA.setModel(new DefaultComboBoxModel<>(names.toArray(new String[0])));
		memberB.setModel(new DefaultComboBoxModel<>(names.toArray(new String[0])));
		String first = names.contains(a) ? a : names.contains(view.self) || names.isEmpty() ? view.self : names.get(0);
		memberA.setSelectedItem(first);
		memberB.setSelectedItem(names.contains(b) && !b.equals(first) ? b
			: names.stream().filter(n -> !n.equals(first)).findFirst().orElse(first));
		fillingMembers = false;
	}

	private void showResults()
	{
		results.removeAll();
		if (view.figures.isEmpty())
		{
			line("Nothing to compare yet. Members appear once they share stats.");
		}
		else if (mode.equals(ITEM))
		{
			item();
		}
		else if (mode.equals(BANKED))
		{
			banked();
		}
		else
		{
			List<String> labels = new ArrayList<>();
			for (StatCategory c : StatCategory.values())
			{
				labels.add(c.label);
			}
			results.add(pills(labels, category.label, l -> category = StatCategory.values()[labels.indexOf(l)]));
			if (mode.equals(COMPARE))
			{
				players();
			}
			else
			{
				legend();
				leaderboard();
			}
		}
		results.revalidate();
		results.repaint();
	}

	// ---- Shared pieces ----

	/** Every member's name in their own colour, so the colours mean something before the first table. */
	private void legend()
	{
		JPanel row = new JPanel(new GridLayout(0, 2, 4, 0));
		row.setBorder(new EmptyBorder(0, 0, 4, 0));
		view.figures.forEach(f -> row.add(small(f.name, colorOf(f.name))));
		results.add(row);
	}

	private Color colorOf(String name)
	{
		for (int i = 0; i < view.figures.size(); i++)
		{
			if (view.figures.get(i).name.equals(name))
			{
				return MemberColors.of(i);
			}
		}
		return GUEST;
	}

	/** An icon label for {@code name}: the skill's, the total or combat icon, else its short text ("QP"). */
	private JLabel iconLabel(String name)
	{
		if (SkillBoard.QUEST_POINTS.equals(name))
		{
			return small("QP", MUTED);
		}
		return new JLabel(icons.computeIfAbsent(name, n ->
		{
			for (Skill s : Skill.values())
			{
				if (s.getName().equals(n))
				{
					return new ImageIcon(skillIcons.getSkillImage(s, true));
				}
			}
			// Not skills in the client's API, so the icon manager has neither: load the client's own files.
			return !SkillBoard.STATS.contains(n) ? null : new ImageIcon(ImageUtil.loadImageResource(
				SkillIconManager.class, "/skill_icons_small/" + (SkillBoard.COMBAT.equals(n) ? "combat" : "overall")
					+ ".png"));
		}));
	}

	/** The group's best figure for {@code stat}, in its holder's colour unless that is shared. */
	private JLabel best(String stat)
	{
		List<SkillBoard.Entry> ranked = SkillBoard.rank(view.figures, stat);
		SkillBoard.Entry first = ranked.get(0);
		boolean alone = first.value != null && (ranked.size() == 1 || ranked.get(1).rank != 1);
		return small(number(first.value), alone ? colorOf(first.name) : Color.WHITE);
	}

	private static String number(Integer v)
	{
		return v == null ? "?" : String.format(Locale.ROOT, "%,d", v);
	}

	private static JLabel small(String text, Color color)
	{
		return Ui.label(text, FontManager.getRunescapeSmallFont(), color);
	}

	private void line(String text)
	{
		results.add(GroupIronmanPanel.text(text, MUTED));
	}

	/** Why a count category shows nothing for {@code who}, or null when there is something to show. */
	private String countNote(List<GroupCompare.Figures> who)
	{
		if (who.stream().allMatch(f -> f.scores == null))
		{
			return "Hiscore counts are not loaded yet. They are looked up when you log in and every 6 hours.";
		}
		return SkillBoard.activeCounts(who, category).isEmpty()
			? "Nobody here is ranked in " + category.label + " on the hiscores yet." : null;
	}

	// ---- Leaderboard ----

	private void leaderboard()
	{
		if (category != StatCategory.SKILLING)
		{
			countList();
			return;
		}
		// The Hiscores-style grid: one tile per stat, tap one to rank the members on it.
		JPanel grid = new JPanel(new GridLayout(0, 3, 2, 2));
		grid.setBorder(new EmptyBorder(0, 0, 4, 0));
		for (String s : SkillBoard.STATS)
		{
			JPanel tile = row(iconLabel(s), best(s), null);
			tile.setBorder(new LineBorder(s.equals(stat) ? ColorScheme.BRAND_ORANGE : ColorScheme.DARKER_GRAY_COLOR));
			tile.setToolTipText(s);
			Ui.clickable(tile, () ->
			{
				stat = s;
				showResults();
			});
			grid.add(tile);
		}
		results.add(grid);
		JPanel card = rankCard(stat);
		card.add(row(iconLabel(stat), small(stat, Color.WHITE), null), 0);
		results.add(card);
	}

	/** Bossing, Activities and Minigames: a row per count anyone has, tap one to rank the group on it. */
	private void countList()
	{
		String note = countNote(view.figures);
		if (note != null)
		{
			line(note);
			return;
		}
		line("Hiscore counts. Tap a row to rank the group.");
		String open = openCount.get(category);
		for (String name : SkillBoard.activeCounts(view.figures, category))
		{
			JPanel row = row(null, small(name, Color.WHITE), best(name));
			row.setBorder(new EmptyBorder(2, 2, 2, 2));
			Ui.clickable(row, () ->
			{
				openCount.put(category, name.equals(open) ? null : name);
				showResults();
			});
			results.add(row);
			if (name.equals(open))
			{
				results.add(rankCard(name));
			}
		}
	}

	/** One stat ranked across the group: place, name in its colour, value, and a bar in the same colour. */
	private JPanel rankCard(String statName)
	{
		JPanel card = Ui.card();
		List<SkillBoard.Entry> ranked = SkillBoard.rank(view.figures, statName);
		int scale = SkillBoard.scale(statName, ranked);
		for (SkillBoard.Entry e : ranked)
		{
			Color c = colorOf(e.name);
			JPanel row = row(small(e.rank == 0 ? "-" : String.valueOf(e.rank), MUTED),
				small(e.name + (e.name.equals(view.self) ? " (you)" : ""), c), small(number(e.value), Color.WHITE));
			row.setToolTipText(e.hint);
			card.add(row);
			if (e.value != null)
			{
				card.add(new LevelBar(e.value, scale, c));
			}
		}
		return card;
	}

	/** {@code left} and {@code right} at the edges (either may be null), {@code middle} taking the rest. */
	private static JPanel row(JLabel left, JLabel middle, JLabel right)
	{
		JPanel row = new JPanel(new BorderLayout(4, 0));
		row.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		row.add(middle, BorderLayout.CENTER);
		if (left != null)
		{
			row.add(left, BorderLayout.WEST);
		}
		if (right != null)
		{
			row.add(right, BorderLayout.EAST);
		}
		return row;
	}

	/** A thin horizontal bar, filled to {@code value} out of {@code scale}. */
	private static final class LevelBar extends JComponent
	{
		private final double fill;

		LevelBar(int value, int scale, Color color)
		{
			fill = Math.min(1, value / (double) scale);
			setForeground(color);
			setPreferredSize(new Dimension(10, 5));
			setMaximumSize(new Dimension(Integer.MAX_VALUE, 5));
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			g.setColor(ColorScheme.DARK_GRAY_COLOR);
			g.fillRect(0, 0, getWidth(), getHeight());
			g.setColor(getForeground());
			g.fillRect(0, 0, (int) Math.round(getWidth() * fill), getHeight());
		}
	}

	// ---- Two side by side ----

	private void players()
	{
		JPanel pair = new JPanel(new GridLayout(1, 2, 2, 0));
		pair.add(memberA);
		pair.add(memberB);
		results.add(pair);
		line("Or type any player's name:");
		results.add(Ui.wide(player));
		results.add(Ui.button("Look up", "Compares with this player's public hiscores", this::lookUp));
		if (!lookupNote.isEmpty())
		{
			line(lookupNote);
		}
		GroupCompare.Figures a = figures((String) memberA.getSelectedItem());
		GroupCompare.Figures b = figures((String) memberB.getSelectedItem());
		List<GroupCompare.Figures> both = Arrays.asList(a, b);
		boolean skills = category == StatCategory.SKILLING;
		String note = skills ? null : countNote(both);
		if (note != null)
		{
			line(note);
		}
		else
		{
			results.add(table(a, b, skills ? SkillBoard.STATS : SkillBoard.activeCounts(both, category), skills));
			line("The higher value is tinted in that player's colour.");
		}
		if (category == StatCategory.BOSSING)
		{
			GroupCompare.bestLines(a, b).forEach(this::line);
		}
	}

	/** The typed player's hiscores, then that player as the second pick. */
	private void lookUp()
	{
		String name = player.getText().trim();
		if (name.isEmpty() || name.length() > MAX_NAME)
		{
			lookupNote = "Type a player name, up to " + MAX_NAME + " characters.";
			showResults();
			return;
		}
		lookupNote = "Looking " + name + " up on the hiscores...";
		showResults();
		actions.lookUp(name, f -> SwingUtilities.invokeLater(() ->
		{
			lookupNote = f == null ? "Could not read " + name + "'s hiscores. Check the name and try again." : "";
			// A member's own row says more than their hiscores: pick it rather than list the name twice.
			String member = names.stream().filter(n -> n.equalsIgnoreCase(name) && figures(n) != guest).findFirst()
				.orElse(null);
			if (f != null)
			{
				guest = member == null ? f : guest;
				fillMembers();
				pick((String) memberA.getSelectedItem(), member == null ? name : member);
			}
			showResults();
		}));
	}

	private GroupCompare.Figures figures(String name)
	{
		return view.figures.stream().filter(f -> f.name.equals(name)).findFirst().orElse(guest);
	}

	private JPanel table(GroupCompare.Figures a, GroupCompare.Figures b, List<String> stats, boolean skills)
	{
		JPanel table = new JPanel(new GridBagLayout());
		table.setBorder(new EmptyBorder(4, 0, 4, 0));
		addRow(table, 0, small(skills ? "Skill" : "Count", MUTED), small(shortName(a.name), colorOf(a.name)),
			small(shortName(b.name), colorOf(b.name)));
		int y = 1;
		for (String s : stats)
		{
			Integer x = SkillBoard.value(a, s);
			Integer z = SkillBoard.value(b, s);
			// "Total", "Combat" and "Quests": the full names do not fit beside two columns.
			String label = s.replace(" level", "").replace(SkillBoard.QUEST_POINTS, "Quests");
			JPanel name = row(skills ? iconLabel(s) : null, small(label, Color.WHITE), null);
			name.setToolTipText(s);
			name.setOpaque(false);
			addRow(table, y++, name, cell(x, z, colorOf(a.name)), cell(z, x, colorOf(b.name)));
		}
		return table;
	}

	private static String shortName(String name)
	{
		return name.length() > 9 ? name.substring(0, 8) + "." : name;
	}

	/** {@code v}, tinted in {@code color} when it is known to be above {@code other}. */
	private static JLabel cell(Integer v, Integer other, Color color)
	{
		boolean higher = v != null && other != null && v > other;
		JLabel l = small(number(v), higher ? color : Color.WHITE);
		l.setHorizontalAlignment(SwingConstants.CENTER);
		l.setOpaque(higher);
		l.setBackground(MemberColors.soft(color));
		return l;
	}

	private static void addRow(JPanel table, int y, Component name, Component a, Component b)
	{
		GridBagConstraints c = new GridBagConstraints();
		c.gridy = y;
		c.fill = GridBagConstraints.HORIZONTAL;
		c.insets = new Insets(1, 1, 1, 1);
		c.weightx = 1;
		table.add(name, c);
		c.weightx = 0;
		c.ipadx = 22;
		table.add(a, c);
		table.add(b, c);
	}

	// ---- Banked experience ----

	private void banked()
	{
		line("Experience the items in each member's bank and inventory would give if used. Levels shown are at least"
			+ " what they would reach.");
		results.add(Ui.checkBox("Count group storage once in the total", withStorage, on ->
		{
			withStorage = on;
			showResults();
		}));
		Map<String, Map<String, Integer>> levels = new HashMap<>();
		view.figures.forEach(f -> levels.put(f.name, f.levels));
		for (String s : BankedXp.lines(view.banked, view.storageBanked, levels, withStorage))
		{
			results.add(GroupIronmanPanel.text(s, s.endsWith(":") ? Color.WHITE : MUTED));
		}
	}

	// ---- Who benefits most ----

	private void item()
	{
		line("Search an item, then pick it from the list:");
		results.add(Ui.wide(item));
		results.add(Ui.button("Search", "Finds items matching the text, for example whip or dragon defender",
			this::searchItems));
		results.add(Ui.wide(hits));
		results.add(Ui.button("Who benefits most?", "Ranks members by what it does for them", this::rank));
		benefitLines.forEach(s -> results.add(GroupIronmanPanel.text(s, Color.WHITE)));
	}

	private void say(String line)
	{
		benefitLines = Collections.singletonList(line);
		showResults();
	}

	/** Looks the typed text up and fills the dropdown with the matches. */
	private void searchItems()
	{
		String q = item.getText().trim();
		if (q.length() < 2)
		{
			say("Type at least two letters of an item name, then press Search.");
			return;
		}
		actions.searchItems(q, matches -> SwingUtilities.invokeLater(() ->
		{
			found = matches;
			hits.setModel(new DefaultComboBoxModel<>(
				matches.stream().map(ItemPrice::getName).toArray(String[]::new)));
			say(matches.isEmpty() ? "No item found for \"" + q + "\"." : "Now press Who benefits most?");
		}));
	}

	private void rank()
	{
		if (hits.getSelectedIndex() < 0)
		{
			say("Search for an item and pick it from the list first.");
			return;
		}
		say("Looking the item up...");
		actions.benefit(found.get(hits.getSelectedIndex()).getId(), lines -> SwingUtilities.invokeLater(() ->
		{
			benefitLines = lines;
			showResults();
		}));
	}
}
