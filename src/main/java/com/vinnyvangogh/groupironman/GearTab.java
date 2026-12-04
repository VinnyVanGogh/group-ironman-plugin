package com.vinnyvangogh.groupironman;

import com.vinnyvangogh.groupironman.GearChecks.Line;
import com.vinnyvangogh.groupironman.GearChecks.Req;
import com.vinnyvangogh.groupironman.GearChecks.Rule;
import com.vinnyvangogh.groupironman.GearChecks.State;
import com.vinnyvangogh.groupironman.GearIcons.Glyph;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import net.runelite.api.Skill;
import net.runelite.client.game.ItemManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.util.AsyncBufferedImage;

/**
 * The panel's Gear tab: "bring this" for the place the player is standing (picked from the region on entry) or one
 * chosen by hand, each line OK, Equip (carried, not worn), Short or Missing, and for a missing one who in the group
 * has it. "Make shopping list" turns every gap into one request and one shopping list; "Edit" changes the list,
 * and the player can add places of their own. Edits are saved for this player only ({@link GearBook}); nothing is
 * sent unless the player presses a request or shopping button.
 */
final class GearTab
{
	private static final Color OK = new Color(0x3A, 0x9A, 0x4A);
	private static final Color EQUIP = new Color(0xC8, 0xA0, 0x2A);
	private static final Color MISSING = new Color(0xB0, 0x2E, 0x26);
	private static final Color MUTED = ColorScheme.LIGHT_GRAY_COLOR;

	/** What the tab's buttons do. {@code done} may be called on any thread. */
	interface Actions
	{
		/**
		 * Sends {@code plan}: its requests as one request named {@code ask}, its shopping onto the player's list
		 * {@code list}; {@code done} gets the line to show.
		 */
		default void gearShoppingList(String ask, String list, GearChecks.Plan plan, Consumer<String> done)
		{
			done.accept("Not available yet.");
		}

		/** Saves the view's {@link GearBook} after an edit. */
		default void saveGearBook()
		{
		}
	}

	/** What a redraw reads. */
	static final class View
	{
		final String self;
		final int region;
		final Map<Integer, Integer> inventory;
		final Map<Integer, Integer> worn;
		final List<GroupSearch.Source> sources;
		final ItemLookup items;
		final GearBook book;
		/** This player's real skill levels; empty before they are known, which hides nothing. */
		final Map<Skill, Integer> levels;

		View(String self, int region, Map<Integer, Integer> inventory, Map<Integer, Integer> worn,
			List<GroupSearch.Source> sources, ItemLookup items, GearBook book)
		{
			this(self, region, inventory, worn, sources, items, book, Collections.emptyMap());
		}

		View(String self, int region, Map<Integer, Integer> inventory, Map<Integer, Integer> worn,
			List<GroupSearch.Source> sources, ItemLookup items, GearBook book, Map<Skill, Integer> levels)
		{
			this.levels = levels;
			this.self = self;
			this.region = region;
			this.inventory = inventory;
			this.worn = worn;
			this.sources = sources;
			this.items = items;
			this.book = book == null ? GearBook.empty() : book;
		}
	}

	private final Actions actions;
	private final ItemManager itemManager;
	private final Runnable redraw;
	private final JComboBox<Rule> picker = new JComboBox<>();
	private final JTextField addName = new JTextField();
	private final JComboBox<GearChecks.Kind> addKind = new JComboBox<>(GearChecks.Kind.values());
	private final JTextField title = new JTextField();
	private String selectedId = GearChecks.RULES.get(0).id;
	private List<String> listed = Collections.emptyList();
	private int lastRegion = Integer.MIN_VALUE;
	private boolean filling;
	private boolean editing;
	private boolean creating;
	private String status = "";

	GearTab(Actions actions, ItemManager itemManager, Runnable redraw)
	{
		this.actions = actions;
		this.itemManager = itemManager;
		this.redraw = redraw;
		addKind.removeItem(GearChecks.Kind.NONE);
		picker.addActionListener(e ->
		{
			Object picked = picker.getSelectedItem();
			if (!filling && picked instanceof Rule)
			{
				selectedId = ((Rule) picked).id;
				status = "";
				redraw.run();
			}
		});
	}

	/** Refills the selector when the book's rules changed (an added, removed or renamed place). */
	private void fill(List<Rule> rules, Rule selected)
	{
		List<String> keys = new ArrayList<>();
		for (Rule r : rules)
		{
			keys.add(r.id + "\n" + r.title);
		}
		filling = true;
		if (!keys.equals(listed))
		{
			picker.removeAllItems();
			rules.forEach(picker::addItem);
			listed = keys;
		}
		// Same ids in the same order as the picker's items, and selected is one of rules itself.
		picker.setSelectedIndex(rules.indexOf(selected));
		filling = false;
	}

	/** On entering a new region, moves the selector to the rule it triggers, if any. Swing thread. */
	private void onRegion(int region, GearBook book)
	{
		Rule r = region == lastRegion ? null : book.forRegion(region);
		lastRegion = region;
		if (r != null)
		{
			selectedId = r.id;
		}
	}

	void draw(JPanel tab, View v)
	{
		GearBook book = v.book;
		onRegion(v.region, book);
		Rule selected = selected(book);
		fill(book.rules(), selected);

		tab.add(GroupIronmanPanel.heading("Bring this"));
		tab.add(GroupIronmanPanel.text("Picks itself when you enter a boss, raid or the Revenant Caves; or choose one."
			+ " Reads what you carry and what the group shares.", MUTED));
		JPanel pick = new JPanel(new BorderLayout(4, 0));
		pick.setBorder(new EmptyBorder(4, 0, 4, 0));
		pick.add(picker, BorderLayout.CENTER);
		JPanel tools = new JPanel(new FlowLayout(FlowLayout.RIGHT, 2, 0));
		JToggleButton edit = new JToggleButton(GearIcons.glyph(Glyph.PENCIL), editing);
		edit.setFocusable(false);
		edit.setToolTipText(editing ? "Done editing" : "Edit this list: items, counts, worn, optional");
		edit.addActionListener(e ->
		{
			editing = !editing;
			status = "";
			redraw.run();
		});
		tools.add(edit);
		tools.add(icon(Glyph.PLUS, "Add a list for a place of your own", () ->
		{
			creating = !creating;
			title.setText("");
			redraw.run();
		}));
		pick.add(tools, BorderLayout.EAST);
		tab.add(pick);
		if (creating)
		{
			tab.add(creator(book, v.region));
		}

		if (book.shippedChanged(selected.id))
		{
			tab.add(shippedChanged(book, selected));
		}

		Set<String> skipped = book.skipped(selected.id);
		for (String fight : selected.fights())
		{
			tab.add(skipToggle(book, selected, fight, skipped.stream().anyMatch(fight::equalsIgnoreCase)));
		}

		List<Line> lines = GearChecks.check(selected, skipped, v.inventory, v.worn, v.sources, v.self,
			v.items, v.levels);
		tab.add(GroupIronmanPanel.text(headline(selected, lines), GearChecks.problems(lines) == 0 ? OK : EQUIP));
		GearChecks.Plan plan = GearChecks.plan(lines);
		if (!plan.empty())
		{
			String name = "Bring this: " + selected.title;
			JButton make = Ui.button("Make shopping list", "Ask the group for what a teammate holds ("
				+ plan.request.size() + "), and list the rest for yourself (" + plan.shop.size() + ")",
				() -> actions.gearShoppingList(name, name, plan, this::show));
			make.setIcon(GearIcons.glyph(Glyph.CART));
			tab.add(Ui.wide(make));
		}
		for (Line line : lines)
		{
			tab.add(row(line));
		}
		if (editing)
		{
			editor(tab, book, selected, v.region);
		}
		if (!status.isEmpty())
		{
			tab.add(GroupIronmanPanel.text(status, MUTED));
		}
	}

	/** The one line the Group page shows: the same check the tab draws, for the same place. Swing thread. */
	String summary(View v)
	{
		GearBook book = v.book;
		onRegion(v.region, book);
		Rule selected = selected(book);
		return headline(selected, GearChecks.check(selected, book.skipped(selected.id), v.inventory, v.worn,
			v.sources, v.self, v.items, v.levels));
	}

	/** The rule the selector points at, falling back to the book's first when it was removed. */
	private Rule selected(GearBook book)
	{
		Rule selected = book.byId(selectedId);
		if (selected == null)
		{
			selected = book.rules().get(0);
			selectedId = selected.id;
		}
		return selected;
	}

	private static String headline(Rule rule, List<Line> lines)
	{
		if (rule.reqs.isEmpty())
		{
			return "Nothing on this list yet: press the pencil to add.";
		}
		int problems = GearChecks.problems(lines);
		return problems == 0 ? "All set for " + rule.title + "."
			: problems + " to sort out for " + rule.title + ".";
	}

	/** An edited starting list whose shipped version changed since: reset to it, or keep the edit and stop asking. */
	private JPanel shippedChanged(GearBook book, Rule rule)
	{
		JPanel box = Ui.card();
		box.add(GroupIronmanPanel.text("The default list for " + rule.title + " changed since you edited it.", EQUIP));
		JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 2, 2));
		buttons.add(resetButton(book, rule, "Replace your edit with the new default list"));
		buttons.add(Ui.button("Keep mine", "Keep your edited list and stop showing this",
			saving(() -> book.keepMine(rule.id))));
		box.add(buttons);
		return box;
	}

	private JButton resetButton(GearBook book, Rule rule, String tooltip)
	{
		JButton reset = Ui.button("Reset to default", tooltip, saving(() -> book.reset(rule.id)));
		reset.setIcon(GearIcons.glyph(Glyph.RESET));
		return reset;
	}

	/** {@code edit} to the book, then save and redraw. */
	private Runnable saving(Runnable edit)
	{
		return () ->
		{
			edit.run();
			actions.saveGearBook();
			redraw.run();
		};
	}

	private JToggleButton skipToggle(GearBook book, Rule rule, String fight, boolean on)
	{
		JToggleButton t = Ui.toggle("Skip " + fight, on, 2);
		t.setToolTipText(on ? "Count " + fight + "'s line again" : "Not fighting " + fight + ": drop that line");
		Runnable save = saving(() -> book.skip(rule.id, fight, t.isSelected()));
		t.addActionListener(e -> save.run());
		return t;
	}

	private JPanel creator(GearBook book, int region)
	{
		JPanel box = Ui.card();
		box.add(GroupIronmanPanel.text("Name your place", MUTED));
		box.add(title);
		// Picked here when made here; the editor that opens next has the toggle to change it.
		box.add(Ui.wide(Ui.button("Create list", null, () ->
		{
			Rule r = book.addCustom(title.getText(), region);
			if (r == null)
			{
				status = "You have " + GearBook.MAX_CUSTOM + " lists already.";
			}
			else
			{
				selectedId = r.id;
				editing = true;
				creating = false;
				status = "";
				actions.saveGearBook();
			}
			redraw.run();
		})));
		return box;
	}

	private JPanel row(Line line)
	{
		JPanel row = new JPanel(new BorderLayout(6, 0));
		row.setBorder(new EmptyBorder(3, 0, 3, 0));
		State state = line.state;
		boolean short_ = state == State.SHORT;
		String tag = short_ ? line.have + "/" + line.req.count : state == State.OK ? "OK"
			: state == State.EQUIP ? "Equip" : "Missing";
		Color color = state == State.OK ? OK : state != State.MISSING ? EQUIP
			: line.req.optional ? MUTED : MISSING;
		row.add(itemIcon(line, color), BorderLayout.WEST);
		JPanel body = new GroupIronmanPanel.Column();
		String count = line.req.count > 1 && !short_ ? " x" + line.req.count : "";
		JLabel head = Ui.label(tag + "  " + line.req.label + count + (line.req.optional ? " (optional)" : ""),
			FontManager.getRunescapeSmallFont(), color);
		head.setToolTipText(line.locked() ? line.req.describe() : line.req.describe(line.options));
		body.add(head);
		if (line.state == State.EQUIP)
		{
			body.add(GroupIronmanPanel.text("In your inventory: wear it.", MUTED));
		}
		else if (line.locked())
		{
			body.add(GroupIronmanPanel.text("You need " + line.lockedBy + " to wear this.", MUTED));
		}
		else if (line.requestable())
		{
			body.add(GroupIronmanPanel.text("Has it: " + String.join("; ", line.holders), MUTED));
			body.add(Ui.button("Request from group", "Ask the group for " + line.itemName, () -> send(line, false)));
		}
		else if (line.nobody())
		{
			// A kind-only line names nothing to buy: the player edits it to name one.
			body.add(GroupIronmanPanel.text("Nobody in the group has shared one.", MUTED));
			if (!line.itemName.isEmpty())
			{
				body.add(Ui.button("Add to shopping", "Put " + line.itemName + " on your own shopping list",
					() -> send(line, true)));
			}
		}
		row.add(body, BorderLayout.CENTER);
		return row;
	}

	/** The item's picture when one is known (the player's own, or a teammate's), else a dot in the state colour. */
	private JLabel itemIcon(Line line, Color color)
	{
		JLabel icon = new JLabel(GearIcons.dot(color));
		icon.setVerticalAlignment(JLabel.TOP);
		if (line.itemId >= 0 && itemManager != null)
		{
			AsyncBufferedImage image = itemManager.getImage(line.itemId);
			if (image != null)
			{
				icon.setIcon(null);
				image.addTo(icon);
			}
		}
		return icon;
	}

	/** The pencil's view: every line with count, worn and optional controls; add by name or by kind. */
	private void editor(JPanel tab, GearBook book, Rule rule, int region)
	{
		JPanel box = Ui.card();
		box.add(GroupIronmanPanel.heading("Edit " + rule.title));
		for (int i = 0; i < rule.reqs.size(); i++)
		{
			box.add(editRow(book, rule, i));
		}
		box.add(GroupIronmanPanel.text("Add an item by name (doses count: \"Prayer potion\")", MUTED));
		JPanel byName = new JPanel(new BorderLayout(4, 0));
		byName.add(addName, BorderLayout.CENTER);
		byName.add(icon(Glyph.PLUS, "Add this item", () ->
		{
			String name = addName.getText().trim();
			if (name.isEmpty())
			{
				return;
			}
			addName.setText("");
			edit(book, rule, rule.reqs.size(), new Req(name, GearChecks.Need.CARRIED, name));
		}), BorderLayout.EAST);
		box.add(byName);
		box.add(GroupIronmanPanel.text("Or any one of a kind", MUTED));
		JPanel byKind = new JPanel(new BorderLayout(4, 0));
		byKind.add(addKind, BorderLayout.CENTER);
		byKind.add(icon(Glyph.PLUS, "Add a line any item of this kind satisfies", () ->
		{
			GearChecks.Kind k = (GearChecks.Kind) addKind.getSelectedItem();
			if (k != null)
			{
				edit(book, rule, rule.reqs.size(), new Req(k.label, Collections.emptyList(),
					GearChecks.Need.CARRIED, 1, k, false, ""));
			}
		}), BorderLayout.EAST);
		box.add(byKind);
		if (rule.custom)
		{
			box.add(GroupIronmanPanel.text("Name", MUTED));
			JPanel name = new JPanel(new BorderLayout(4, 0));
			JTextField field = new JTextField(rule.title);
			name.add(field, BorderLayout.CENTER);
			name.add(icon(Glyph.PENCIL, "Rename", () -> change(book, new Rule(rule.id, field.getText(), rule.regions, rule.reqs, true))),
				BorderLayout.EAST);
			box.add(name);
			JPanel more = new JPanel(new FlowLayout(FlowLayout.LEFT, 2, 2));
			// On: picked on entering this area. Off: opened by hand only. Off with no area known stays off.
			boolean picked = rule.regions.length > 0;
			JToggleButton here = Ui.toggle("Pick it here", picked, 2);
			here.setEnabled(picked || region > 0);
			here.setToolTipText(picked ? "Only open this list by hand" : "Open this list when you enter this area");
			here.addActionListener(e -> change(book, new Rule(rule.id, rule.title,
			picked ? new int[0] : new int[] {region}, rule.reqs, true)));
			more.add(here);
			more.add(icon(Glyph.CROSS, "Delete this list", saving(() ->
			{
				book.remove(rule.id);
				selectedId = GearChecks.RULES.get(0).id;
				editing = false;
			})));
			box.add(more);
		}
		else if (book.edited(rule.id))
		{
			box.add(Ui.wide(resetButton(book, rule, "Put back the shipped list for " + rule.title)));
		}
		tab.add(box);
	}

	private JPanel editRow(GearBook book, Rule rule, int i)
	{
		Req req = rule.reqs.get(i);
		JPanel row = new GroupIronmanPanel.Column();
		row.setBorder(new EmptyBorder(2, 0, 2, 0));
		JLabel label = Ui.label(req.label + (req.fight.isEmpty() ? "" : " (" + req.fight + ")"),
			FontManager.getRunescapeSmallFont(), null);
		label.setToolTipText(req.describe());
		row.add(label);
		JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT, 2, 0));
		boolean worn = req.need == GearChecks.Need.WORN;
		controls.add(icon(Glyph.MINUS, "One fewer", () -> edit(book, rule, i, req.count(req.count - 1))));
		controls.add(Ui.label(Integer.toString(req.count), FontManager.getRunescapeSmallFont(), null));
		controls.add(icon(Glyph.PLUS, "One more", () -> edit(book, rule, i, req.count(req.count + 1))));
		JToggleButton wear = Ui.toggle("Worn", worn, 0);
		wear.setToolTipText(worn ? "Carried is enough" : "Must be worn");
		wear.addActionListener(e -> edit(book, rule, i, new Req(req.label, req.names,
			worn ? GearChecks.Need.CARRIED : GearChecks.Need.WORN, req.count, req.kind, req.optional, req.fight)));
		controls.add(wear);
		JToggleButton opt = Ui.toggle("Optional", req.optional, 0);
		opt.setToolTipText("Optional lines are shown but never counted or put on a shopping list");
		opt.addActionListener(e -> edit(book, rule, i, req.optional(!req.optional)));
		controls.add(opt);
		controls.add(icon(Glyph.CROSS, "Remove this line", () -> edit(book, rule, i, null)));
		row.add(controls);
		return row;
	}

	/** Line {@code i} of {@code rule} becomes {@code req}: past the last line adds it, null removes line i. */
	private void edit(GearBook book, Rule rule, int i, Req req)
	{
		List<Req> next = new ArrayList<>(rule.reqs);
		if (req == null)
		{
			next.remove(i);
		}
		else if (i == next.size())
		{
			next.add(req);
		}
		else
		{
			next.set(i, req);
		}
		change(book, rule.withReqs(next));
	}

	private void change(GearBook book, Rule after)
	{
		if (after.reqs.size() > GearBook.MAX_LINES)
		{
			status = "A list holds " + GearBook.MAX_LINES + " lines at most.";
		}
		else if (book.put(after))
		{
			actions.saveGearBook();
			status = "";
		}
		redraw.run();
	}

	private static JButton icon(Glyph glyph, String tooltip, Runnable action)
	{
		JButton b = new JButton(GearIcons.glyph(glyph));
		b.setFocusable(false);
		b.setToolTipText(tooltip);
		b.setMargin(new java.awt.Insets(2, 2, 2, 2));
		b.addActionListener(e -> action.run());
		return b;
	}

	/** One line's own button: a request named after the item, or onto the player's "Shopping" list. */
	private void send(Line line, boolean shopping)
	{
		List<GearChecks.Want> one = Collections.singletonList(new GearChecks.Want(line.itemName,
			Math.max(1, line.short_())));
		List<GearChecks.Want> none = Collections.emptyList();
		actions.gearShoppingList(line.itemName, GroupShopping.GEAR_LIST, new GearChecks.Plan(shopping ? none : one,
			shopping ? one : none), this::show);
	}

	private void show(String text)
	{
		SwingUtilities.invokeLater(() ->
		{
			status = text == null ? "" : text;
			redraw.run();
		});
	}
}
