package com.vinnyvangogh.groupironman;

import com.google.gson.*;
import java.util.*;
import java.util.List;

/**
 * Two more kinds inside a {@link VvgGroupIronmanMessage}, next to Shopping Run's ({@link ShoppingRun}):
 *
 * <ul>
 * <li>{@code pbs}: the sender's boss personal bests ({@link PersonalBests}), seconds by boss name.</li>
 * <li>{@code ach}: the sender's quest points, quest states and diary tiers ({@link AchievementState}).</li>
 * </ul>
 *
 * <p>A build without them ignores both as unknown kinds. Every field is bounded by the value classes' own caps; a
 * field of the wrong type makes the whole message unreadable (null), never a partial one.
 */
final class MemberProgressCodec
{
	static final String BESTS = "pbs";
	static final String ACHIEVEMENTS = "ach";
	/** One collection log page: name {@code n}, obtained item ids {@code i}, read-at millis {@code t}. */
	static final String CLOG_PAGE = "clg";
	static final int MAX_CHARS = GroupCodec.MAX_PAYLOAD_CHARS * 2;

	private MemberProgressCodec()
	{
	}

	/** A cheap look before decoding: every party message passes through here. */
	static boolean isProgress(String payload)
	{
		return payload != null && (payload.contains("\"k\":\"" + BESTS + "\"")
			|| payload.contains("\"k\":\"" + ACHIEVEMENTS + "\"") || payload.contains("\"k\":\"" + CLOG_PAGE + "\""));
	}

	static String encode(Gson gson, PersonalBests p)
	{
		JsonObject o = GroupCodec.header(BESTS);
		JsonObject b = new JsonObject();
		p.all().forEach(b::addProperty);
		o.add("b", b);
		return gson.toJson(o);
	}

	static String encode(Gson gson, AchievementState a)
	{
		JsonObject o = GroupCodec.header(ACHIEVEMENTS);
		o.addProperty("qp", a.questPoints());
		o.add("f", strings(a.finished()));
		o.add("s", strings(a.inProgress()));
		JsonObject d = new JsonObject();
		a.diaries().forEach(d::addProperty);
		o.add("d", d);
		// Combat tasks and collection log: absent from an older sender, which a receiver shows as not shared.
		optional(o, "cp", a.caPoints());
		optional(o, "ct", a.caTier());
		optional(o, "co", a.clogSlots());
		optional(o, "cm", a.clogTotal());
		return gson.toJson(o);
	}

	static String encodePage(Gson gson, String page, int[] ids, long at)
	{
		JsonObject o = GroupCodec.header(CLOG_PAGE);
		o.addProperty("n", page);
		o.addProperty("t", at);
		JsonArray a = new JsonArray();
		Arrays.stream(ids).forEach(a::add);
		o.add("i", a);
		return gson.toJson(o);
	}

	/** One page merged into {@code into}; null when unreadable or not a page. */
	static ClogPages decodePage(Gson gson, String json, ClogPages into)
	{
		JsonObject in = GroupCodec.object(gson, json, MAX_CHARS);
		try
		{
			if (in == null || !CLOG_PAGE.equals(in.get("k").getAsString()) || !in.get("i").isJsonArray())
			{
				return null;
			}
			JsonArray a = in.getAsJsonArray("i");
			int[] ids = new int[Math.min(a.size(), ClogPages.MAX_IDS)];
			for (int i = 0; i < ids.length; i++)
			{
				ids[i] = a.get(i).getAsInt();
			}
			return into.with(in.get("n").getAsString(), ids, in.get("t").getAsLong());
		}
		catch (RuntimeException e)
		{
			return null;
		}
	}

	private static void optional(JsonObject o, String key, int value)
	{
		if (value >= 0)
		{
			o.addProperty(key, value);
		}
	}

	private static int optional(JsonObject o, String key)
	{
		JsonElement e = o.get(key);
		return e == null || !e.isJsonPrimitive() ? -1 : e.getAsInt();
	}

	static PersonalBests decodeBests(Gson gson, String json)
	{
		JsonObject in = GroupCodec.object(gson, json, MAX_CHARS);
		if (in == null || !BESTS.equals(in.has("k") && in.get("k").isJsonPrimitive() ? in.get("k").getAsString() : ""))
		{
			return null;
		}
		try
		{
			JsonElement b = in.get("b");
			if (b == null || !b.isJsonObject())
			{
				return null;
			}
			Map<String, Double> out = new TreeMap<>();
			for (Map.Entry<String, JsonElement> e : b.getAsJsonObject().entrySet())
			{
				if (e.getValue().isJsonPrimitive())
				{
					out.put(e.getKey(), e.getValue().getAsDouble());
				}
			}
			return PersonalBests.of(out);
		}
		catch (RuntimeException e)
		{
			return null;
		}
	}

	static AchievementState decodeAchievements(Gson gson, String json)
	{
		JsonObject in = GroupCodec.object(gson, json, MAX_CHARS);
		if (in == null || !ACHIEVEMENTS.equals(in.has("k") && in.get("k").isJsonPrimitive()
			? in.get("k").getAsString() : ""))
		{
			return null;
		}
		try
		{
			JsonElement qp = in.get("qp");
			Map<String, Integer> diaries = new TreeMap<>();
			JsonElement d = in.get("d");
			if (d != null)
			{
				if (!d.isJsonObject())
				{
					return null;
				}
				for (Map.Entry<String, JsonElement> e : d.getAsJsonObject().entrySet())
				{
					diaries.put(e.getKey(), e.getValue().getAsInt());
				}
			}
			List<String> f = names(in.get("f"));
			List<String> s = names(in.get("s"));
			if (f == null || s == null)
			{
				return null;
			}
			return AchievementState.of(qp == null ? 0 : qp.getAsInt(), f, s, diaries)
				.withTasks(optional(in, "cp"), optional(in, "ct"), optional(in, "co"), optional(in, "cm"));
		}
		catch (RuntimeException e)
		{
			return null;
		}
	}

	/** Null when present and not an array of strings. */
	private static List<String> names(JsonElement e)
	{
		List<String> out = new ArrayList<>();
		if (e == null)
		{
			return out;
		}
		if (!e.isJsonArray())
		{
			return null;
		}
		for (JsonElement s : e.getAsJsonArray())
		{
			if (out.size() >= AchievementState.MAX_QUESTS)
			{
				break;
			}
			if (s.isJsonPrimitive())
			{
				out.add(s.getAsString());
			}
		}
		return out;
	}

	private static JsonArray strings(Iterable<String> values)
	{
		JsonArray out = new JsonArray();
		values.forEach(out::add);
		return out;
	}
}
