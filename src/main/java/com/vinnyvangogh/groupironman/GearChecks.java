package com.vinnyvangogh.groupironman;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import net.runelite.api.EquipmentInventorySlot;
import net.runelite.api.Skill;

/**
 * "Bring this": a small table of gear worth carrying to a boss, a raid lobby or the Revenant Caves, checked against
 * what this player carries now, and for each gap who in the group holds it. Pure logic: the panel draws it, the
 * plugin supplies the player's region and the group's items. {@link GearBook} holds the player's own edits.
 *
 * <p>Items are matched by name, so a dose or charge variant ("Super combat potion(3)") still counts, or by
 * {@link Kind}: "any ranged weapon" reads the item's equipment slot and {@link ItemStyles} bits, so a weapon the
 * table never names still satisfies it. The table is a starting set of well-known gear, not a guide: the group
 * owns what each rule asks for, and every line can be edited.
 */
final class GearChecks
{
	/** Where an item must be for its line to be satisfied. */
	enum Need
	{
		/** Worn: in the inventory it reads "Equip". */
		WORN,
		/** Anywhere on the player: worn or in the inventory. */
		CARRIED
	}

	/** How a line stands for the player. */
	enum State
	{
		OK,
		/** In the inventory, but the rule wants it worn. */
		EQUIP,
		/** Some carried, fewer than the line asks for. */
		SHORT,
		/** Not carried at all. */
		MISSING
	}

	/** "Any one of" a kind of item, worked out from the item's stats rather than its name. */
	enum Kind
	{
		NONE("Named items only", 0, 0),
		ANY_WEAPON("Any weapon", ItemStyles.MELEE | ItemStyles.RANGED | ItemStyles.MAGIC, 0),
		MELEE_WEAPON("Any melee weapon", ItemStyles.MELEE, ItemStyles.RANGED | ItemStyles.MAGIC),
		RANGED_WEAPON("Any ranged weapon", ItemStyles.RANGED, 0),
		MAGIC_WEAPON("Any magic weapon", ItemStyles.MAGIC, 0),
		/** Ahrim at Barrows: anything that is not a magic weapon. */
		NON_MAGIC_WEAPON("Any melee or ranged weapon", ItemStyles.MELEE | ItemStyles.RANGED, ItemStyles.MAGIC);

		final String label;
		/** {@link ItemStyles} bits: at least one of {@code any}, none of {@code not}. */
		private final int any;
		private final int not;

		Kind(String label, int any, int not)
		{
			this.label = label;
			this.any = any;
			this.not = not;
		}

		@Override
		public String toString()
		{
			return label;
		}

		/** Whether an item worn in {@code slot} with {@link ItemStyles} bits {@code styles} is this kind. */
		boolean accepts(int slot, int styles)
		{
			return slot == WEAPON_SLOT && (styles & any) != 0 && (styles & not) == 0;
		}
	}

	static final int WEAPON_SLOT = EquipmentInventorySlot.WEAPON.getSlotIdx();
	static final int MAX_COUNT = 1000;

	/**
	 * One thing to bring: any one of {@link #names}, or any item of {@link #kind}, satisfies it; the first name
	 * stands for it when requested or listed.
	 */
	static final class Req
	{
		final String label;
		final List<String> names;
		final Need need;
		/** How many to carry (doses and charges count as one item each); worn lines need one. */
		final int count;
		final Kind kind;
		/** Shown, but never counted as a problem nor put on a shopping list. */
		final boolean optional;
		/** The sub-fight this line is for ("Ahrim"), empty for the whole trip; skipping the fight drops it. */
		final String fight;

		Req(String label, Need need, String... names)
		{
			this(label, Arrays.asList(names), need, 1, Kind.NONE, false, "");
		}

		Req(String label, List<String> names, Need need, int count, Kind kind, boolean optional, String fight)
		{
			this.label = label;
			this.names = Collections.unmodifiableList(new ArrayList<>(names));
			this.need = need == null ? Need.CARRIED : need;
			this.count = Math.max(1, Math.min(MAX_COUNT, count));
			this.kind = kind == null ? Kind.NONE : kind;
			this.optional = optional;
			this.fight = fight == null ? "" : fight.trim();
		}

		Req count(int n)
		{
			return new Req(label, names, need, n, kind, optional, fight);
		}

		Req optional(boolean on)
		{
			return new Req(label, names, need, count, kind, on, fight);
		}

		/** What the tooltip lists: the names, or the kind when there are none. */
		String describe()
		{
			return describe(names);
		}

		/** The tooltip for {@code shown} of its names: those the player can wear. */
		String describe(List<String> shown)
		{
			// Count, optional and the fight show on the row itself.
			return (kind == Kind.NONE ? "Any of: " : kind.label + (shown.isEmpty() ? "" : ", e.g. "))
				+ String.join(", ", shown) + (need == Need.WORN ? " (worn)" : "");
		}
	}

	/** One place or activity and what to bring there. */
	static final class Rule
	{
		final String id;
		final String title;
		/** Regions that trigger it on entry; empty for a rule picked by hand only. */
		final int[] regions;
		final List<Req> reqs;
		/** A player's own place, not one of {@link #RULES}. */
		final boolean custom;

		Rule(String id, String title, int[] regions, Req... reqs)
		{
			this(id, title, regions, Arrays.asList(reqs), false);
		}

		Rule(String id, String title, int[] regions, List<Req> reqs, boolean custom)
		{
			this.id = id;
			this.title = title;
			this.regions = regions == null ? NONE : regions.clone();
			this.reqs = Collections.unmodifiableList(new ArrayList<>(reqs));
			this.custom = custom;
		}

		Rule withReqs(List<Req> next)
		{
			return new Rule(id, title, regions, next, custom);
		}

		/** The sub-fights its lines name, in table order: the panel's skip toggles. */
		List<String> fights()
		{
			Set<String> out = new LinkedHashSet<>();
			for (Req r : reqs)
			{
				if (!r.fight.isEmpty())
				{
					out.add(r.fight);
				}
			}
			return new ArrayList<>(out);
		}

		@Override
		public String toString()
		{
			return title;
		}
	}

	/** One checked line. */
	static final class Line
	{
		final Req req;
		final State state;
		/** How many matching items the player carries (worn ones included). */
		final int have;
		/** Members (never this player) holding a match, with where: "Alex (bank)"; empty when nobody does. */
		final List<String> holders;
		/**
		 * The item to request or list: a name from {@link Req#names} a teammate holds, a teammate's item of the
		 * line's kind, or the first name; empty for a kind-only line nobody holds.
		 */
		final String itemName;
		/** An item id to draw for the line (the player's own match, else a teammate's), or -1. */
		final int itemId;
		/** The names of {@link Req#names} this player's levels can wear; all of them when levels are unknown. */
		final List<String> options;
		/** When no option can be worn: the cheapest way in, "10 Defence"; null otherwise. */
		final String lockedBy;

		Line(Req req, State state, int have, List<String> holders, String itemName, int itemId, List<String> options,
			String lockedBy)
		{
			this.req = req;
			this.state = state;
			this.have = have;
			this.holders = holders;
			this.itemName = itemName;
			this.itemId = itemId;
			this.options = options;
			this.lockedBy = lockedBy;
		}

		/** Missing, and nothing on the line can be worn yet at this player's levels. */
		boolean locked()
		{
			return state == State.MISSING && lockedBy != null;
		}

		boolean lacking()
		{
			return state == State.MISSING || state == State.SHORT;
		}

		/** How many more to get. */
		int short_()
		{
			return Math.max(0, req.count - have);
		}

		/** A teammate has it and this player is short: the panel offers "Request from group". */
		boolean requestable()
		{
			return lacking() && !holders.isEmpty();
		}

		/** Nobody has it: the panel offers to put it on a shopping list. */
		boolean nobody()
		{
			return lacking() && holders.isEmpty() && lockedBy == null;
		}
	}

	/** One item of a "Make shopping list" plan. */
	static final class Want
	{
		final String name;
		final int quantity;

		Want(String name, int quantity)
		{
			this.name = name;
			this.quantity = quantity;
		}
	}

	/** What "Make shopping list" sends: requests to the group first, then what nobody holds. No name twice. */
	static final class Plan
	{
		final List<Want> request;
		final List<Want> shop;

		Plan(List<Want> request, List<Want> shop)
		{
			this.request = request;
			this.shop = shop;
		}

		boolean empty()
		{
			return request.isEmpty() && shop.isEmpty();
		}
	}

	private static final int[] NONE = {};

	/** Revenant Caves: 12701-12703 and 12957-12959 are the cave regions Plugin Hub revenant plugins use (unverified in game). */
	private static final int[] REV_CAVES = {12701, 12702, 12703, 12957, 12958, 12959};

	private static final List<String> FOOD = Arrays.asList("Shark", "Manta ray", "Anglerfish", "Dark crab", "Karambwan");
	private static final List<String> PRAYER = Arrays.asList("Prayer potion", "Super restore");
	private static final List<String> SUPER_COMBAT = Arrays.asList("Super combat potion", "Divine super combat potion");
	private static final List<String> ANTIVENOM = Arrays.asList("Anti-venom+", "Anti-venom", "Antidote++");
	private static final List<String> ANTIFIRE_POTION = Arrays.asList("Extended super antifire",
		"Super antifire potion", "Extended antifire", "Antifire potion");
	private static final List<String> DRAGONFIRE_SHIELD = Arrays.asList("Dragonfire shield", "Anti-dragon shield",
		"Ancient wyvern shield", "Dragonfire ward");
	private static final List<String> ANTIFIRE = concat(ANTIFIRE_POTION, DRAGONFIRE_SHIELD);

	private static List<String> concat(List<String> a, List<String> b)
	{
		List<String> out = new ArrayList<>(a);
		out.addAll(b);
		return Collections.unmodifiableList(out);
	}

	/** A carried line of {@code count} of any of {@code names}. */
	private static Req req(String label, int count, List<String> names)
	{
		return new Req(label, names, Need.CARRIED, count, Kind.NONE, false, "");
	}

	private static Req kind(String label, Need need, Kind kind, String... examples)
	{
		return new Req(label, Arrays.asList(examples), need, 1, kind, false, "");
	}

	/**
	 * The starting table, in the order the selector lists it. Reviewed against the wiki on 2026-11-24:
	 * <ul>
	 * <li>Barrows, https://oldschool.runescape.wiki/w/Barrows/Strategies : a spade digs into the mounds; the
	 * crypts drain Prayer; any style works on the brothers, but "Ahrim is weakest to ranged and will be harder to
	 * hit without Air spells", so his line asks for a melee or ranged weapon and can be skipped; the Barrows
	 * teleport tablet lands next to the entrance (optional).</li>
	 * <li>Vorkath, https://oldschool.runescape.wiki/w/Vorkath/Strategies : "Full damage protection requires both a
	 * super antifire potion and a dragonfire protection shield", and anti-venom; ranged (crossbows, blowpipe) is the
	 * usual style, a lance the melee one (edit the line to use it).</li>
	 * <li>Zulrah, https://oldschool.runescape.wiki/w/Zulrah/Strategies : anti-venom, ranged and magic, 1-3 prayer
	 * potions or super restores, a ring of recoil or suffering for the snakelings (optional).</li>
	 * <li>Revenant Caves, https://oldschool.runescape.wiki/w/Revenant_Caves : the bracelet of ethereum cuts their
	 * damage by 75% (optional). The page does not say a Salve amulet works there, so that line is optional
	 * (unverified).</li>
	 * <li>Chambers of Xeric, https://oldschool.runescape.wiki/w/Chambers_of_Xeric : potions are made inside from
	 * gourds and a pickaxe spawns in the Guardian room, so both are optional.</li>
	 * <li>Theatre of Blood and Tombs of Amascut, https://oldschool.runescape.wiki/w/Theatre_of_Blood/Strategies and
	 * https://oldschool.runescape.wiki/w/Tombs_of_Amascut/Strategies : setups carry super restores and super combat;
	 * ToA hands out supplies inside, so stamina stays optional.</li>
	 * <li>Slayer: https://oldschool.runescape.wiki/w/Gargoyle (a rock hammer, rock thrownhammer or granite hammer),
	 * https://oldschool.runescape.wiki/w/Banshee (earmuffs or a slayer helmet, worn),
	 * https://oldschool.runescape.wiki/w/Dragonfire (an anti-dragon shield or antifire).</li>
	 * </ul>
	 */
	static final List<Rule> RULES = Collections.unmodifiableList(Arrays.asList(
		new Rule("revs", "Revenant Caves", REV_CAVES,
			new Req("Salve amulet", Need.WORN, "Salve amulet(ei)", "Salve amulet(e)", "Salve amulet(i)", "Salve amulet")
				.optional(true),
			new Req("Bracelet of ethereum", Need.WORN, "Bracelet of ethereum").optional(true),
			new Req("Ranged or magic weapon", Need.WORN, "Craw's bow", "Webweaver bow", "Thammaron's sceptre",
				"Accursed sceptre", "Toxic blowpipe", "Twisted bow"),
			req("Prayer restore",2, PRAYER),
			req("Food",6, FOOD),
			new Req("Teleport out", Need.CARRIED, "Ring of dueling", "Amulet of glory", "Ring of wealth")),
		new Rule("vorkath", "Vorkath", new int[] {9023},
			req("Antifire potion", 1, ANTIFIRE_POTION),
			new Req("Dragonfire shield", DRAGONFIRE_SHIELD, Need.WORN, 1, Kind.NONE, false, ""),
			req("Antivenom",1, ANTIVENOM),
			kind("Ranged weapon", Need.WORN, Kind.RANGED_WEAPON, "Dragon hunter crossbow", "Armadyl crossbow",
				"Rune crossbow", "Toxic blowpipe", "Twisted bow"),
			new Req("Ranging potion", Need.CARRIED, "Ranging potion", "Divine ranging potion", "Bastion potion"),
			req("Food",8, FOOD)),
		new Rule("zulrah", "Zulrah", new int[] {9007},
			req("Antivenom",1, ANTIVENOM),
			kind("Magic weapon", Need.WORN, Kind.MAGIC_WEAPON, "Trident of the swamp", "Sanguinesti staff",
				"Trident of the seas", "Tumeken's shadow"),
			kind("Ranged weapon", Need.CARRIED, Kind.RANGED_WEAPON, "Toxic blowpipe", "Twisted bow",
				"Armadyl crossbow", "Magic shortbow"),
			req("Prayer restore",2, PRAYER),
			req("Food",8, FOOD),
			new Req("Recoil ring", Need.WORN, "Ring of suffering (ri)", "Ring of suffering (r)", "Ring of recoil")
				.optional(true)),
		new Rule("barrows", "Barrows", new int[] {14131, 14231},
			new Req("Spade", Need.CARRIED, "Spade"),
			kind("Weapon (any style)", Need.WORN, Kind.ANY_WEAPON, "Abyssal whip", "Toxic blowpipe",
				"Trident of the seas", "Rune crossbow"),
			new Req("Not magic, for Ahrim", Arrays.asList("Rune crossbow", "Toxic blowpipe", "Abyssal whip"),
				Need.CARRIED, 1, Kind.NON_MAGIC_WEAPON, false, "Ahrim"),
			req("Prayer restore",4, PRAYER),
			req("Food",6, FOOD),
			new Req("Barrows teleport", Need.CARRIED, "Barrows teleport").optional(true)),
		new Rule("cox", "Chambers of Xeric", new int[] {4662, 4663, 4918, 4919, 12889},
			req("Super combat",1, SUPER_COMBAT).optional(true),
			req("Prayer restore",2, PRAYER).optional(true),
			new Req("Pickaxe", Need.CARRIED, "Dragon pickaxe", "Rune pickaxe", "Crystal pickaxe", "Infernal pickaxe")
				.optional(true),
			req("Food",4, FOOD)),
		new Rule("tob", "Theatre of Blood", new int[] {14642},
			req("Super combat",1, SUPER_COMBAT),
			req("Prayer restore",2, PRAYER),
			req("Food",4, FOOD),
			new Req("Rune pouch", Need.CARRIED, "Rune pouch", "Divine rune pouch")),
		new Rule("toa", "Tombs of Amascut", new int[] {13454, 14160, 14162, 14164},
			req("Prayer restore",2, PRAYER),
			req("Super combat",1, SUPER_COMBAT),
			req("Food",4, FOOD),
			new Req("Stamina", Need.CARRIED, "Stamina potion", "Energy potion").optional(true)),
		new Rule("slayer-fire", "Slayer: dragons and fire-breathers", NONE,
			req("Antifire", 1, ANTIFIRE),
			new Req("Slayer helmet or Black mask", Need.WORN, "Slayer helmet (i)", "Slayer helmet", "Black mask (i)",
				"Black mask")),
		new Rule("slayer-gargoyle", "Slayer: gargoyles", NONE,
			new Req("Rock hammer", Need.CARRIED, "Rock hammer", "Granite hammer", "Rock thrownhammer")),
		new Rule("slayer-banshee", "Slayer: banshees and cave horrors", NONE,
			new Req("Earmuffs or helmet", Need.WORN, "Earmuffs", "Slayer helmet (i)", "Slayer helmet",
				"Witchwood icon"))));

	private GearChecks()
	{
	}

	static Rule byId(String id)
	{
		for (Rule r : RULES)
		{
			if (r.id.equals(id))
			{
				return r;
			}
		}
		return null;
	}

	/** The rule whose region is {@code region}, or null. */
	static Rule forRegion(int region)
	{
		return forRegion(RULES, region);
	}

	static Rule forRegion(Collection<Rule> rules, int region)
	{
		for (Rule r : rules)
		{
			for (int id : r.regions)
			{
				if (id == region)
				{
					return r;
				}
			}
		}
		return null;
	}

	/** Whether {@code itemName} is {@code wanted}: the same name, or it with a dose or charge count after it. */
	static boolean matches(String itemName, String wanted)
	{
		String n = itemName.toLowerCase(Locale.ROOT).trim();
		String w = wanted.toLowerCase(Locale.ROOT).trim();
		return n.equals(w) || n.startsWith(w + "(") && !w.endsWith(")");
	}

	/**
	 * The item id for {@code name}: the first matching hit of {@code search} (the tradeable item search, id to name,
	 * best first), else the lowest matching id this client has a name for ({@code known}: items the player or a
	 * teammate holds), so an untradeable a member owns still resolves. Null when neither knows it.
	 */
	static Integer resolveId(String name, Function<String, Map<Integer, String>> search, Map<Integer, String> known)
	{
		for (Map.Entry<Integer, String> h : search.apply(name).entrySet())
		{
			if (matches(h.getValue(), name))
			{
				return h.getKey();
			}
		}
		Integer best = null;
		for (Map.Entry<Integer, String> e : known.entrySet())
		{
			// The lowest id is the unnoted item: a noted copy shares the name and sits one above.
			if (matches(e.getValue(), name) && (best == null || e.getKey() < best))
			{
				best = e.getKey();
			}
		}
		return best;
	}

	/** Item ids for {@code wants}, quantities merged by id (larger wins); names nothing resolves go in {@code notFound}. */
	static Map<Integer, Integer> resolveWants(List<Want> wants, Function<String, Map<Integer, String>> search,
		Map<Integer, String> known, List<String> notFound)
	{
		Map<Integer, Integer> out = new LinkedHashMap<>();
		for (Want w : wants)
		{
			Integer id = resolveId(w.name, search, known);
			if (id == null)
			{
				notFound.add(w.name);
			}
			else
			{
				out.merge(id, w.quantity, Math::max);
			}
		}
		return out;
	}

	/**
	 * Drops from {@code want} every item already listed in at least the wanted quantity ({@code listed}: what this
	 * client already sent Group Shopping), so pressing "Make shopping list" twice adds nothing twice.
	 * Returns how many were dropped.
	 */
	static int dropListed(Map<Integer, Integer> want, Map<Integer, Integer> listed)
	{
		int before = want.size();
		want.entrySet().removeIf(e -> listed.getOrDefault(e.getKey(), 0) >= e.getValue());
		return before - want.size();
	}

	/** Whether item {@code id} satisfies {@code req}: one of its names, or its kind. */
	static boolean satisfies(int id, Req req, ItemLookup lookup)
	{
		String name = lookup.name(id);
		for (String wanted : req.names)
		{
			if (matches(name, wanted))
			{
				return true;
			}
		}
		return req.kind.accepts(lookup.slot(id), lookup.combatStyles(id));
	}

	/** How many items in {@code items} satisfy {@code req}; the first match's id goes in {@code first[0]}. */
	private static int count(Map<Integer, Integer> items, Req req, ItemLookup lookup, int[] first)
	{
		int n = 0;
		for (Map.Entry<Integer, Integer> e : items.entrySet())
		{
			if (e.getValue() <= 0 || !satisfies(e.getKey(), req, lookup))
			{
				continue;
			}
			if (first[0] < 0)
			{
				first[0] = e.getKey();
			}
			n = (int) Math.min(MAX_COUNT, (long) n + e.getValue());
		}
		return n;
	}

	/**
	 * Every line of {@code rule} for this player, less those of a sub-fight in {@code skipped}: worn and inventory
	 * as the roster last had them. {@code sources} is {@link GroupRoster#searchSources()}; a teammate's inventory,
	 * equipment, bank, containers and the group storage count as "has it", and the player's own sources never do.
	 */
	static List<Line> check(Rule rule, Set<String> skipped, Map<Integer, Integer> inventory,
		Map<Integer, Integer> worn, List<GroupSearch.Source> sources, String self, ItemLookup lookup)
	{
		return check(rule, skipped, inventory, worn, sources, self, lookup, Collections.emptyMap());
	}

	/** Skill levels an item asks for before it can be worn, from each item's OSRS Wiki page; by lower-case name. */
	private static final Map<String, Map<Skill, Integer>> WEAR = new LinkedHashMap<>();

	private static void wear(Object... namesThenPairs)
	{
		int i = 0;
		List<String> names = new ArrayList<>();
		while (namesThenPairs[i] instanceof String)
		{
			names.add(((String) namesThenPairs[i++]).toLowerCase(Locale.ROOT));
		}
		Map<Skill, Integer> needs = new LinkedHashMap<>();
		for (; i < namesThenPairs.length; i += 2)
		{
			needs.put((Skill) namesThenPairs[i], (Integer) namesThenPairs[i + 1]);
		}
		names.forEach(n -> WEAR.put(n, needs));
	}

	static
	{
		// Wiki: Slayer helmet "requires 10 Defence to equip"; Black mask 20 Strength, 10 Defence (and 40 Combat,
		// which is not a skill); Earmuffs 15 Slayer; Witchwood icon 35 Slayer; Dragonfire shield 75 Defence.
		wear("Slayer helmet (i)", "Slayer helmet", Skill.DEFENCE, 10);
		wear("Black mask (i)", "Black mask", Skill.STRENGTH, 20, Skill.DEFENCE, 10);
		wear("Earmuffs", Skill.SLAYER, 15);
		wear("Witchwood icon", Skill.SLAYER, 35);
		wear("Dragonfire shield", Skill.DEFENCE, 75);
		wear("Craw's bow", Skill.RANGED, 60);
		wear("Toxic blowpipe", Skill.RANGED, 75);
		wear("Twisted bow", Skill.RANGED, 85);
		wear("Dragon crossbow", Skill.RANGED, 64);
		wear("Armadyl crossbow", Skill.RANGED, 70);
		wear("Zaryte crossbow", Skill.RANGED, 80);
		wear("Thammaron's sceptre", Skill.MAGIC, 60);
		wear("Accursed sceptre", Skill.MAGIC, 70);
		wear("Sanguinesti staff", Skill.MAGIC, 82);
		wear("Tumeken's shadow", Skill.MAGIC, 85);
		wear("Abyssal whip", Skill.ATTACK, 70);
		wear("Abyssal tentacle", Skill.ATTACK, 75);
		wear("Dragon scimitar", Skill.ATTACK, 60);
		wear("Ghrazi rapier", Skill.ATTACK, 80);
	}

	/** What {@code levels} still lack to wear {@code item}: empty when it can be worn or a level is unknown. */
	private static List<String> unmet(String item, Map<Skill, Integer> levels)
	{
		List<String> out = new ArrayList<>();
		WEAR.getOrDefault(item.toLowerCase(Locale.ROOT), Collections.emptyMap()).forEach((skill, level) ->
		{
			Integer have = levels.get(skill);
			if (have != null && have < level)
			{
				out.add(level + " " + skill.getName());
			}
		});
		return out;
	}

	/**
	 * As above, with this player's real {@code levels} (empty when unknown): a line looks for, requests and lists
	 * only the names they can wear, and one with none wearable is locked; what they already carry still counts.
	 */
	static List<Line> check(Rule rule, Set<String> skipped, Map<Integer, Integer> inventory,
		Map<Integer, Integer> worn, List<GroupSearch.Source> sources, String self, ItemLookup lookup,
		Map<Skill, Integer> levels)
	{
		List<Line> out = new ArrayList<>();
		for (Req full : rule.reqs)
		{
			if (skipped.stream().anyMatch(full.fight::equalsIgnoreCase))
			{
				continue;
			}
			List<String> usable = new ArrayList<>();
			String cheapest = null;
			for (String name : full.names)
			{
				List<String> lacking = unmet(name, levels);
				if (lacking.isEmpty())
				{
					usable.add(name);
				}
				else if (cheapest == null || lacking.size() < cheapest.split(" and ").length)
				{
					cheapest = String.join(" and ", lacking);
				}
			}
			Req req = usable.size() == full.names.size() ? full
				: new Req(full.label, usable, full.need, full.count, full.kind, full.optional, full.fight);
			int[] mine = {-1};
			int wearing = count(worn, full, lookup, mine);
			int carrying = count(inventory, full, lookup, mine);
			State state;
			int have;
			if (req.need == Need.WORN)
			{
				have = wearing + carrying;
				state = wearing > 0 ? State.OK : carrying > 0 ? State.EQUIP : State.MISSING;
			}
			else
			{
				have = Math.min(MAX_COUNT, wearing + carrying);
				state = have >= req.count ? State.OK : have > 0 ? State.SHORT : State.MISSING;
			}
			// A kind line still accepts any item of its kind, so only a named line can be locked.
			boolean locked = state == State.MISSING && usable.isEmpty() && cheapest != null && full.kind == Kind.NONE;
			List<String> holders = (state == State.MISSING || state == State.SHORT) && !locked
				? holders(req, sources, self, lookup) : Collections.<String>emptyList();
			List<String> named = req.names.isEmpty() ? full.names : req.names;
			String itemName = named.isEmpty() ? "" : named.get(0);
			int itemId = mine[0];
			if (!holders.isEmpty())
			{
				int[] held = {-1};
				itemName = heldName(req, sources, self, lookup, held);
				if (itemId < 0)
				{
					itemId = held[0];
				}
			}
			out.add(new Line(full, state, have, holders, itemName, itemId, Collections.unmodifiableList(usable),
				locked ? cheapest : null));
		}
		return out;
	}

	/**
	 * The first of the requirement's names that a teammate holds, else the name of a teammate's item of its kind;
	 * the id goes in {@code id[0]}.
	 */
	private static String heldName(Req req, List<GroupSearch.Source> sources, String self, ItemLookup lookup,
		int[] id)
	{
		for (String wanted : req.names)
		{
			Req one = new Req(req.label, Collections.singletonList(wanted), req.need, 1, Kind.NONE, false, "");
			for (GroupSearch.Source s : sources)
			{
				if (!s.member.equalsIgnoreCase(self) && count(s.items, one, lookup, id) > 0)
				{
					return wanted;
				}
			}
		}
		for (GroupSearch.Source s : sources)
		{
			if (!s.member.equalsIgnoreCase(self) && count(s.items, req, lookup, id) > 0)
			{
				return lookup.name(id[0]);
			}
		}
		return req.names.isEmpty() ? "" : req.names.get(0);
	}

	private static List<String> holders(Req req, List<GroupSearch.Source> sources, String self, ItemLookup lookup)
	{
		Map<String, String> byMember = new LinkedHashMap<>();
		for (GroupSearch.Source s : sources)
		{
			if (s.member.equalsIgnoreCase(self) || count(s.items, req, lookup, new int[] {-1}) == 0)
			{
				continue;
			}
			byMember.merge(s.member, s.where, (a, b) -> a.equals(b) || a.contains(b) ? a : a + ", " + b);
		}
		TreeSet<String> sorted = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
		byMember.forEach((member, where) -> sorted.add(member + " (" + where + ")"));
		return new ArrayList<>(sorted);
	}

	/** Lines the player still has to act on; optional lines never count. */
	static int problems(List<Line> lines)
	{
		int n = 0;
		for (Line l : lines)
		{
			if (l.state != State.OK && !l.req.optional)
			{
				n++;
			}
		}
		return n;
	}

	/**
	 * "Make shopping list": every missing or short line that is neither optional nor locked, those a teammate holds
	 * as a request to the group, the rest for this player's own list. An item named by two lines appears once, as a request if
	 * either line is requestable, at the larger of the two quantities. A kind-only line nobody holds names nothing
	 * to list and is left out; its row says nobody has one.
	 */
	static Plan plan(List<Line> lines)
	{
		Map<String, Want> request = new LinkedHashMap<>();
		Map<String, Want> shop = new LinkedHashMap<>();
		for (Line l : lines)
		{
			if (!l.lacking() || l.req.optional || l.locked() || l.itemName.isEmpty())
			{
				continue;
			}
			String key = l.itemName.toLowerCase(Locale.ROOT);
			Want want = new Want(l.itemName, Math.max(1, l.short_()));
			if (l.requestable() || request.containsKey(key))
			{
				// A key is never in both maps: a request takes over the item from the shopping side.
				Want had = shop.remove(key);
				request.merge(key, had == null ? want : larger(had, want), GearChecks::larger);
			}
			else
			{
				shop.merge(key, want, GearChecks::larger);
			}
		}
		return new Plan(new ArrayList<>(request.values()), new ArrayList<>(shop.values()));
	}

	/** The first line's spelling of the name, at the larger quantity. */
	private static Want larger(Want first, Want next)
	{
		return new Want(first.name, Math.max(first.quantity, next.quantity));
	}
}
