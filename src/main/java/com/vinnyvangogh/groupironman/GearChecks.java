package com.vinnyvangogh.groupironman;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import lombok.RequiredArgsConstructor;
import net.runelite.api.Skill;

/**
 * "Bring this": a small table of gear worth carrying to a boss, a raid lobby or the Revenant Caves, checked against
 * what this player carries now, and for each gap who in the group holds it. Pure logic: the panel draws it, the
 * plugin supplies the player's region and the group's items.
 *
 * <p>Items are matched by name, never by id, so a dose or charge variant ("Super combat potion(3)") still counts and
 * the table needs no item ids to go stale. The table is a starting set of well-known gear, not a guide: the group
 * owns what each rule asks for.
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
		/** Not carried at all. */
		MISSING
	}

	/** One thing to bring: any one of {@link #names} satisfies it, the first name stands for it when requested. */
	static final class Req
	{
		final String label;
		final List<String> names;
		final Need need;

		Req(String label, Need need, String... names)
		{
			this.label = label;
			this.need = need;
			this.names = Collections.unmodifiableList(Arrays.asList(names));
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

		Rule(String id, String title, int[] regions, Req... reqs)
		{
			this.id = id;
			this.title = title;
			this.regions = regions;
			this.reqs = Collections.unmodifiableList(Arrays.asList(reqs));
		}

		@Override
		public String toString()
		{
			return title;
		}
	}

	/** One checked line. */
	@RequiredArgsConstructor
	static final class Line
	{
		final Req req;
		final State state;
		/** Members (never this player) holding a match, with where: "Alex (bank)"; empty when nobody does. */
		final List<String> holders;
		/** The name from {@link Req#names} a teammate holds, to request or list; the first name when nobody does. */
		final String itemName;
		/** The names of {@link Req#names} this player's levels can wear; all of them when levels are unknown. */
		final List<String> options;
		/** When no option can be worn: the cheapest way in, "10 Defence"; null otherwise. */
		final String lockedBy;

		/** Missing, and nothing on the line can be worn yet at this player's levels. */
		boolean locked()
		{
			return state == State.MISSING && lockedBy != null;
		}

		/** A teammate has it and this player does not: the panel offers "Request from group". */
		boolean requestable()
		{
			return state == State.MISSING && !holders.isEmpty();
		}

		/** Nobody has it: the panel offers to put it on a shopping list. */
		boolean nobody()
		{
			return state == State.MISSING && holders.isEmpty() && lockedBy == null;
		}
	}

	private static final int[] NONE = {};

	/** Revenant Caves: 12701-12703 and 12957-12959 are the cave regions Plugin Hub revenant plugins use (unverified in game). */
	private static final int[] REV_CAVES = {12701, 12702, 12703, 12957, 12958, 12959};

	private static final Req FOOD = new Req("Food", Need.CARRIED, "Shark", "Manta ray", "Anglerfish", "Dark crab");
	private static final Req RAID_FOOD = new Req("Food", Need.CARRIED, "Shark", "Manta ray", "Anglerfish", "Karambwan");
	private static final Req PRAYER = new Req("Prayer restore", Need.CARRIED, "Prayer potion", "Super restore");
	private static final Req SUPER_COMBAT = new Req("Super combat", Need.CARRIED, "Super combat potion",
		"Divine super combat potion");
	private static final Req ANTIVENOM = new Req("Antivenom", Need.CARRIED, "Anti-venom+", "Anti-venom", "Antidote++");

	/** The starting table, in the order the selector lists it. */
	static final List<Rule> RULES = Collections.unmodifiableList(Arrays.asList(
		new Rule("revs", "Revenant Caves", REV_CAVES,
			new Req("Salve amulet", Need.WORN, "Salve amulet(ei)", "Salve amulet(e)", "Salve amulet(i)", "Salve amulet"),
			new Req("Ranged or magic weapon", Need.WORN, "Craw's bow", "Webweaver bow", "Thammaron's sceptre",
				"Accursed sceptre", "Toxic blowpipe", "Twisted bow"),
			PRAYER,
			FOOD,
			new Req("Teleport out", Need.CARRIED, "Ring of dueling", "Amulet of glory", "Ring of wealth")),
		new Rule("vorkath", "Vorkath", new int[] {9023},
			new Req("Antifire", Need.CARRIED, "Extended super antifire", "Super antifire potion", "Extended antifire",
				"Antifire potion", "Anti-dragon shield", "Dragonfire shield", "Ancient wyvern shield"),
			ANTIVENOM,
			new Req("Ranged weapon", Need.WORN, "Twisted bow", "Toxic blowpipe", "Dragon crossbow", "Armadyl crossbow",
				"Zaryte crossbow"),
			new Req("Ranging potion", Need.CARRIED, "Ranging potion", "Divine ranging potion", "Bastion potion"),
			FOOD),
		new Rule("zulrah", "Zulrah", new int[] {9007},
			ANTIVENOM,
			new Req("Magic weapon", Need.WORN, "Trident of the swamp", "Sanguinesti staff", "Trident of the seas",
				"Tumeken's shadow"),
			new Req("Ranged weapon", Need.CARRIED, "Toxic blowpipe", "Twisted bow", "Armadyl crossbow"),
			PRAYER,
			FOOD),
		new Rule("barrows", "Barrows", new int[] {14131, 14231},
			new Req("Spade", Need.CARRIED, "Spade"),
			PRAYER,
			new Req("Melee weapon", Need.WORN, "Abyssal whip", "Abyssal tentacle", "Dragon scimitar",
				"Ghrazi rapier", "Scythe of vitur"),
			FOOD),
		new Rule("cox", "Chambers of Xeric", new int[] {4662, 4663, 4918, 4919, 12889},
			SUPER_COMBAT,
			PRAYER,
			new Req("Rope", Need.CARRIED, "Rope"),
			new Req("Pickaxe", Need.CARRIED, "Dragon pickaxe", "Rune pickaxe", "Crystal pickaxe", "Infernal pickaxe"),
			RAID_FOOD),
		new Rule("tob", "Theatre of Blood", new int[] {14642},
			SUPER_COMBAT,
			PRAYER,
			RAID_FOOD,
			new Req("Rune pouch", Need.CARRIED, "Rune pouch", "Divine rune pouch")),
		new Rule("toa", "Tombs of Amascut", new int[] {13454, 14160, 14162, 14164},
			PRAYER,
			SUPER_COMBAT,
			RAID_FOOD,
			new Req("Stamina", Need.CARRIED, "Stamina potion", "Energy potion")),
		new Rule("slayer-fire", "Slayer: dragons and fire-breathers", NONE,
			new Req("Antifire", Need.CARRIED, "Extended super antifire", "Super antifire potion", "Extended antifire",
				"Antifire potion", "Anti-dragon shield", "Dragonfire shield"),
			new Req("Slayer helmet or Black mask", Need.WORN, "Slayer helmet (i)", "Slayer helmet", "Black mask (i)",
				"Black mask")),
		new Rule("slayer-gargoyle", "Slayer: gargoyles", NONE,
			new Req("Rock hammer", Need.CARRIED, "Rock hammer", "Granite hammer")),
		new Rule("slayer-banshee", "Slayer: banshees and cave horrors", NONE,
			new Req("Earmuffs or helmet", Need.WORN, "Earmuffs", "Slayer helmet (i)", "Slayer helmet",
				"Witchwood icon"))));

	private GearChecks()
	{
	}

	/** The rule whose region is {@code region}, or null. */
	static Rule forRegion(int region)
	{
		for (Rule r : RULES)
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

	private static boolean any(Map<Integer, Integer> items, Req req, ItemLookup lookup)
	{
		for (Map.Entry<Integer, Integer> e : items.entrySet())
		{
			if (e.getValue() <= 0)
			{
				continue;
			}
			String name = lookup.name(e.getKey());
			for (String wanted : req.names)
			{
				if (matches(name, wanted))
				{
					return true;
				}
			}
		}
		return false;
	}

	/** The skill levels an item asks for before it can be worn; from the OSRS Wiki page of each item. */
	private static final Map<String, Map<Skill, Integer>> WEAR = new LinkedHashMap<>();

	private static void wear(String item, Skill skill, int level)
	{
		WEAR.computeIfAbsent(item.toLowerCase(Locale.ROOT), k -> new LinkedHashMap<>()).put(skill, level);
	}

	static
	{
		// Wiki: Slayer helmet "requires 10 Defence to equip"; Black mask 20 Strength, 10 Defence (and 40 Combat,
		// which is not a skill); Earmuffs 15 Slayer; Witchwood icon 35 Slayer; Dragonfire shield 75 Defence.
		for (String n : new String[] {"Slayer helmet (i)", "Slayer helmet"})
		{
			wear(n, Skill.DEFENCE, 10);
		}
		for (String n : new String[] {"Black mask (i)", "Black mask"})
		{
			wear(n, Skill.STRENGTH, 20);
			wear(n, Skill.DEFENCE, 10);
		}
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

	static List<Line> check(Rule rule, Map<Integer, Integer> inventory, Map<Integer, Integer> worn,
		List<GroupSearch.Source> sources, String self, ItemLookup lookup, Map<Skill, Integer> levels)
	{
		List<Line> out = new ArrayList<>();
		for (Req full : rule.reqs)
		{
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
			// What is already carried counts whatever the levels say; only what to look for is narrowed.
			Req req = usable.size() == full.names.size() ? full
				: new Req(full.label, full.need, usable.toArray(new String[0]));
			boolean wearing = any(worn, full, lookup);
			boolean carrying = any(inventory, full, lookup);
			State state;
			if (wearing || carrying && req.need == Need.CARRIED)
			{
				state = State.OK;
			}
			else if (carrying)
			{
				state = State.EQUIP;
			}
			else
			{
				state = State.MISSING;
			}
			boolean locked = state == State.MISSING && usable.isEmpty();
			List<String> holders = state == State.MISSING && !locked ? holders(req, sources, self, lookup)
				: Collections.<String>emptyList();
			out.add(new Line(full, state, holders, holders.isEmpty() ? full.names.get(0)
				: heldName(req, sources, self, lookup), Collections.unmodifiableList(usable),
				locked ? cheapest : null));
		}
		return out;
	}

	/** The first of the requirement's names that a teammate holds. */
	private static String heldName(Req req, List<GroupSearch.Source> sources, String self, ItemLookup lookup)
	{
		for (String wanted : req.names)
		{
			Req one = new Req(req.label, req.need, wanted);
			for (GroupSearch.Source s : sources)
			{
				if (!s.member.equalsIgnoreCase(self) && any(s.items, one, lookup))
				{
					return wanted;
				}
			}
		}
		return req.names.get(0);
	}

	private static List<String> holders(Req req, List<GroupSearch.Source> sources, String self, ItemLookup lookup)
	{
		Map<String, String> byMember = new LinkedHashMap<>();
		for (GroupSearch.Source s : sources)
		{
			if (s.member.equalsIgnoreCase(self) || !any(s.items, req, lookup))
			{
				continue;
			}
			byMember.merge(s.member, s.where, (a, b) -> a.equals(b) || a.contains(b) ? a : a + ", " + b);
		}
		TreeSet<String> sorted = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
		for (Map.Entry<String, String> e : byMember.entrySet())
		{
			String where = e.getValue();
			sorted.add(e.getKey() + " (" + where + ")");
		}
		return new ArrayList<>(sorted);
	}

	/** Lines the player still has to act on. */
	static int problems(List<Line> lines)
	{
		int n = 0;
		for (Line l : lines)
		{
			if (l.state != State.OK)
			{
				n++;
			}
		}
		return n;
	}
}
