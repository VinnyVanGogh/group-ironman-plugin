package com.vinnyvangogh.groupironman;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.vinnyvangogh.groupironman.GearChecks.Req;
import com.vinnyvangogh.groupironman.GearChecks.Rule;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The player's own "Bring this" table: their edits to the starting rules ({@link GearChecks#RULES}), their own
 * places, and which sub-fights they skip. Kept as JSON in one hidden config key
 * ({@link GroupIronmanConfig#KEY_GEAR_BOOK}); an empty or unreadable key is the starting table unchanged. Never
 * sent to the group. Every method is synchronized: the panel edits it on the Swing thread and region entry reads
 * it on the client thread.
 */
final class GearBook
{
	static final int MAX_CUSTOM = 30;
	static final int MAX_LINES = 40;
	static final int MAX_NAMES = 20;
	static final int MAX_TEXT = 60;
	static final String CUSTOM_PREFIX = "custom-";

	/**
	 * One rule as saved. Its lines are {@link Req}s as Gson writes them (label, names, need, count, kind, optional,
	 * fight; enums by name); read back, each goes through {@link #toReq}, since Gson skips the constructor and
	 * leaves an unknown enum name null.
	 */
	static final class RuleSpec
	{
		String id;
		String title;
		int[] regions;
		List<Req> lines;
		/** An edited starting rule: {@link #fingerprint} of the shipped list it was edited from. */
		String base;
	}

	/** The whole key. */
	static final class Data
	{
		int v = 1;
		Map<String, RuleSpec> edits = new LinkedHashMap<>();
		List<RuleSpec> custom = new ArrayList<>();
		Map<String, List<String>> skips = new LinkedHashMap<>();
	}

	private final Map<String, Rule> edits = new LinkedHashMap<>();
	/**
	 * Per edited starting rule, the shipped list it was edited from. An edit is a full copy, so a later fix to
	 * {@link GearChecks#RULES} never reaches it; a differing fingerprint lets the panel say so and offer a reset.
	 */
	private final Map<String, String> bases = new LinkedHashMap<>();
	private final List<Rule> custom = new ArrayList<>();
	private final Map<String, Set<String>> skips = new LinkedHashMap<>();

	/** The starting table, nothing edited. */
	static GearBook empty()
	{
		return new GearBook();
	}

	/** Reads the key; blank, broken or a later version's JSON it cannot read gives the starting table. */
	static GearBook parse(Gson gson, String json)
	{
		GearBook book = new GearBook();
		if (json == null || json.trim().isEmpty())
		{
			return book;
		}
		Data data;
		try
		{
			data = gson.fromJson(json, Data.class);
		}
		catch (JsonParseException | IllegalStateException e)
		{
			return book;
		}
		if (data == null)
		{
			return book;
		}
		if (data.edits != null)
		{
			for (Map.Entry<String, RuleSpec> e : data.edits.entrySet())
			{
				Rule base = GearChecks.byId(e.getKey());
				Rule r = base == null ? null : toRule(e.getValue(), base.id, false);
				if (r != null)
				{
					book.edits.put(base.id, new Rule(base.id, base.title, base.regions, r.reqs, false));
					String from = e.getValue().base;
					// No fingerprint: saved before they were kept, so take the shipped list as the one edited.
					book.bases.put(base.id, from == null || from.isEmpty() ? fingerprint(base) : from);
				}
			}
		}
		if (data.custom != null)
		{
			for (RuleSpec spec : data.custom)
			{
				String id = spec == null ? null : spec.id;
				if (id == null || !id.startsWith(CUSTOM_PREFIX) || book.byId(id) != null
					|| book.custom.size() >= MAX_CUSTOM)
				{
					continue;
				}
				Rule r = toRule(spec, id, true);
				if (r != null)
				{
					book.custom.add(r);
				}
			}
		}
		if (data.skips != null)
		{
			// skip() trims each name and drops any no line of the rule names (blank ones included).
			data.skips.forEach((id, fights) ->
			{
				if (id != null && fights != null)
				{
					fights.forEach(f -> book.skip(id, f, true));
				}
			});
		}
		return book;
	}

	synchronized String toJson(Gson gson)
	{
		Data data = new Data();
		for (Rule r : edits.values())
		{
			RuleSpec spec = toSpec(r);
			spec.base = bases.get(r.id);
			data.edits.put(r.id, spec);
		}
		for (Rule r : custom)
		{
			data.custom.add(toSpec(r));
		}
		for (Map.Entry<String, Set<String>> e : skips.entrySet())
		{
			data.skips.put(e.getKey(), new ArrayList<>(e.getValue()));
		}
		return gson.toJson(data);
	}

	/** Nothing edited, added or skipped: the key can stay unset. */
	synchronized boolean isEmpty()
	{
		return edits.isEmpty() && custom.isEmpty() && skips.isEmpty();
	}

	/** Every rule in selector order: the starting table with edits applied, then the player's own places. */
	synchronized List<Rule> rules()
	{
		List<Rule> out = new ArrayList<>();
		for (Rule r : GearChecks.RULES)
		{
			out.add(edits.getOrDefault(r.id, r));
		}
		out.addAll(custom);
		return out;
	}

	synchronized Rule byId(String id)
	{
		for (Rule r : custom)
		{
			if (r.id.equals(id))
			{
				return r;
			}
		}
		Rule base = GearChecks.byId(id);
		return base == null ? null : edits.getOrDefault(id, base);
	}

	/** The rule for {@code region}: a player's own place first, so they can take over a starting one's region. */
	synchronized Rule forRegion(int region)
	{
		Rule own = GearChecks.forRegion(custom, region);
		if (own != null)
		{
			return own;
		}
		Rule base = GearChecks.forRegion(region);
		return base == null ? null : edits.getOrDefault(base.id, base);
	}

	/** A starting rule the player has changed: the panel offers "Reset to default". */
	synchronized boolean edited(String id)
	{
		return edits.containsKey(id);
	}

	/**
	 * An edited starting rule whose shipped list has changed since the player edited it: the panel offers
	 * "Reset to default" or "Keep mine".
	 */
	synchronized boolean shippedChanged(String id)
	{
		Rule base = GearChecks.byId(id);
		return base != null && edits.containsKey(id) && !fingerprint(base).equals(bases.get(id));
	}

	/** "Keep mine": the player has seen the shipped change and keeps their edit; stops {@link #shippedChanged}. */
	synchronized void keepMine(String id)
	{
		Rule base = GearChecks.byId(id);
		if (base != null && edits.containsKey(id))
		{
			bases.put(id, fingerprint(base));
		}
	}

	/** Saves {@code r} over the rule with its id; false for an unknown id. */
	synchronized boolean put(Rule r)
	{
		List<Req> lines = r.reqs.size() > MAX_LINES ? r.reqs.subList(0, MAX_LINES) : r.reqs;
		for (int i = 0; i < custom.size(); i++)
		{
			if (custom.get(i).id.equals(r.id))
			{
				custom.set(i, new Rule(r.id, cleanTitle(r.title), r.regions, lines, true));
				pruneSkips(r.id);
				return true;
			}
		}
		Rule base = GearChecks.byId(r.id);
		if (base == null)
		{
			return false;
		}
		edits.put(base.id, new Rule(base.id, base.title, base.regions, lines, false));
		// Kept from the first edit: a later edit must not hide a shipped change the player has not answered.
		bases.putIfAbsent(base.id, fingerprint(base));
		pruneSkips(base.id);
		return true;
	}

	/** Puts a starting rule back as shipped. */
	synchronized void reset(String id)
	{
		edits.remove(id);
		bases.remove(id);
		pruneSkips(id);
	}

	/** A new place of the player's own, triggered by {@code region} when it is above 0; null when the book is full. */
	synchronized Rule addCustom(String title, int region)
	{
		if (custom.size() >= MAX_CUSTOM)
		{
			return null;
		}
		int n = 1;
		while (byId(CUSTOM_PREFIX + n) != null)
		{
			n++;
		}
		Rule r = new Rule(CUSTOM_PREFIX + n, cleanTitle(title),
			region > 0 ? new int[] {region} : new int[0], Collections.emptyList(), true);
		custom.add(r);
		return r;
	}

	/** Removes a place of the player's own; starting rules are reset, never removed. */
	synchronized boolean remove(String id)
	{
		boolean removed = custom.removeIf(r -> r.id.equals(id));
		if (removed)
		{
			skips.remove(id);
		}
		return removed;
	}

	synchronized Set<String> skipped(String id)
	{
		Set<String> s = skips.get(id);
		return s == null ? Collections.emptySet() : Collections.unmodifiableSet(new LinkedHashSet<>(s));
	}

	synchronized void skip(String id, String fight, boolean on)
	{
		Set<String> s = skips.computeIfAbsent(id, k -> new LinkedHashSet<>());
		if (on)
		{
			s.add(clean(fight));
		}
		else
		{
			s.removeIf(f -> f.equalsIgnoreCase(fight));
		}
		if (s.isEmpty())
		{
			skips.remove(id);
		}
		pruneSkips(id);
	}

	/**
	 * Drops skips no line of the rule names any more (a fight edited away, a rule gone), so a stale skip never
	 * comes back to hide a line the player adds later.
	 */
	private void pruneSkips(String id)
	{
		Set<String> s = skips.get(id);
		if (s == null)
		{
			return;
		}
		Rule r = byId(id);
		if (r != null)
		{
			List<String> fights = r.fights();
			s.removeIf(f -> fights.stream().noneMatch(f::equalsIgnoreCase));
		}
		if (r == null || s.isEmpty())
		{
			skips.remove(id);
		}
	}

	/**
	 * A stable summary of a rule's lines (String#hashCode is fixed by the language spec), so the saved value
	 * still compares equal after a client restart or update when the shipped list did not change.
	 */
	static String fingerprint(Rule r)
	{
		StringBuilder sb = new StringBuilder();
		for (Req q : r.reqs)
		{
			sb.append(String.join("\u0001", q.label, String.join("\u0002", q.names), q.need.name(),
				String.valueOf(q.count), q.kind.name(), String.valueOf(q.optional), q.fight)).append('\u0003');
		}
		return Integer.toHexString(sb.toString().hashCode()) + "-" + r.reqs.size();
	}

	private static String clean(String s)
	{
		if (s == null)
		{
			return "";
		}
		String t = s.trim();
		return t.length() > MAX_TEXT ? t.substring(0, MAX_TEXT) : t;
	}

	private static String cleanTitle(String s)
	{
		String t = clean(s);
		return t.isEmpty() ? "My list" : t;
	}

	private static Rule toRule(RuleSpec spec, String id, boolean isCustom)
	{
		if (spec == null)
		{
			return null;
		}
		List<Req> reqs = new ArrayList<>();
		if (spec.lines != null)
		{
			for (Req l : spec.lines)
			{
				Req r = toReq(l);
				if (r != null && reqs.size() < MAX_LINES)
				{
					reqs.add(r);
				}
			}
		}
		int[] regions = spec.regions == null ? new int[0] : spec.regions;
		return new Rule(id, cleanTitle(spec.title), regions, reqs, isCustom);
	}

	/**
	 * A saved line made whole: Gson filled its fields without the constructor, so any may be null (an unknown or
	 * lower-case enum name too, which falls back to the constructor's default) and the count may be 0.
	 */
	private static Req toReq(Req l)
	{
		if (l == null)
		{
			return null;
		}
		String label = clean(l.label);
		List<String> names = new ArrayList<>();
		if (l.names != null)
		{
			for (String n : l.names)
			{
				String t = clean(n);
				if (!t.isEmpty() && names.size() < MAX_NAMES)
				{
					names.add(t);
				}
			}
		}
		if (label.isEmpty() || names.isEmpty() && (l.kind == null || l.kind == GearChecks.Kind.NONE))
		{
			return null;
		}
		return new Req(label, names, l.need, l.count, l.kind, l.optional, clean(l.fight));
	}

	private static RuleSpec toSpec(Rule r)
	{
		RuleSpec s = new RuleSpec();
		s.id = r.id;
		s.title = r.title;
		s.regions = r.regions;
		s.lines = r.reqs;
		return s;
	}
}
