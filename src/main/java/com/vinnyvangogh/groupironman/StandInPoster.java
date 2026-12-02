package com.vinnyvangogh.groupironman;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A member whose client runs the plugin but cannot post to Discord (no Discord Runner, or no connection with that
 * event kind ticked) would never have their events posted: each client posts only its own, and the posting for
 * members without the plugin covers no one else. This closes the gap.
 *
 * <p>Each member shares a {@link Capability} over the party: which kinds they post for themselves, which kinds they
 * opted out of, and which kinds their client could post for someone else. {@link #posts} then decides, from those
 * alone, whether this client posts a member's event: only when the member does not post it themselves, has not
 * opted out, and this client is the one chosen among the capable ones ({@link ChannelPosts#leads}: the leader first,
 * else the first by name), so every event is posted exactly once.
 */
final class StandInPoster
{
	/** The {@code k} of the capability payload; not a {@link GroupCodec.Kind}, so older builds ignore it. */
	static final String KIND = "canpost";

	private StandInPoster()
	{
	}

	/** What one member's client says about posting. Immutable. */
	static final class Capability
	{
		/** Kinds this member's own client posts for them. */
		final Set<GroupEvent.Type> own;
		/** "Don't post my events": nothing of theirs is posted by anyone. */
		final boolean optedOutAll;
		/** Kinds they opted out of. */
		final Set<GroupEvent.Type> optedOut;
		/** Kinds this member's client could post for another member. */
		final Set<GroupEvent.Type> standIn;

		Capability(Set<GroupEvent.Type> own, boolean optedOutAll, Set<GroupEvent.Type> optedOut,
			Set<GroupEvent.Type> standIn)
		{
			this.own = copy(own);
			this.optedOutAll = optedOutAll;
			this.optedOut = copy(optedOut);
			this.standIn = copy(standIn);
		}

		@Override
		public boolean equals(Object o)
		{
			if (!(o instanceof Capability))
			{
				return false;
			}
			Capability c = (Capability) o;
			return own.equals(c.own) && optedOutAll == c.optedOutAll && optedOut.equals(c.optedOut)
				&& standIn.equals(c.standIn);
		}

		@Override
		public int hashCode()
		{
			return own.hashCode() * 31 + standIn.hashCode() + (optedOutAll ? 1 : 0) + optedOut.hashCode() * 7;
		}
	}

	/**
	 * This client's capability. {@code posting}: Discord Runner is installed with its switch on. {@code discord}:
	 * the kinds the group's settings send to Discord, with and without this member's own opt-outs.
	 */
	static Capability of(boolean posting, EventSettings mine, EventSettings withoutOptOuts, MemberPrefs prefs)
	{
		Set<GroupEvent.Type> own = EnumSet.noneOf(GroupEvent.Type.class);
		Set<GroupEvent.Type> stand = EnumSet.noneOf(GroupEvent.Type.class);
		if (posting)
		{
			for (GroupEvent.Type t : mine.discord)
			{
				if (prefs.posts(t))
				{
					own.add(t);
				}
			}
			stand.addAll(withoutOptOuts.discord);
		}
		return new Capability(own, prefs.all, prefs.noPost, stand);
	}

	/**
	 * Whether this client posts {@code event}, one of {@code member}'s, for them.
	 *
	 * @param caps every member's last capability, by {@link GroupMembers#key}
	 * @param self this player's name
	 * @param mine this client's own capability
	 * @param onlineOthers the plugin users online besides this player
	 * @param leader the group's signed leader, empty when unknown
	 */
	static boolean posts(GroupEvent.Type type, String member, Map<String, Capability> caps, String self,
		Capability mine, Collection<String> onlineOthers, boolean syncing, String leader)
	{
		String key = GroupMembers.key(member);
		if (key.isEmpty() || key.equals(GroupMembers.key(self)) || !mine.standIn.contains(type))
		{
			return false;
		}
		Capability theirs = caps.get(key);
		if (theirs == null || theirs.optedOutAll || theirs.optedOut.contains(type) || theirs.own.contains(type))
		{
			// Unknown (an older build, or not heard yet: it posts for itself), opted out, or posting for themselves.
			return false;
		}
		List<String> capable = new ArrayList<>();
		for (String other : onlineOthers)
		{
			String k = GroupMembers.key(other);
			Capability c = caps.get(k);
			if (!k.equals(key) && c != null && c.standIn.contains(type))
			{
				capable.add(other);
			}
		}
		return ChannelPosts.leads(self, syncing, capable, leader);
	}

	/** {@code {"v":1,"k":"canpost","o":[...],"a":bool,"n":[...],"s":[...]}}. */
	static String encode(Gson gson, Capability c)
	{
		JsonObject o = GroupCodec.header(KIND);
		o.add("o", codes(c.own));
		o.addProperty("a", c.optedOutAll);
		o.add("n", codes(c.optedOut));
		o.add("s", codes(c.standIn));
		return gson.toJson(o);
	}

	static boolean isCapability(Gson gson, String json)
	{
		JsonObject in = GroupCodec.object(gson, json, GroupCodec.MAX_PAYLOAD_CHARS);
		JsonElement k = in == null ? null : in.get("k");
		return k != null && k.isJsonPrimitive() && KIND.equals(k.getAsString());
	}

	/** The capability in {@code json}, or null when it is not one. Unknown kinds are skipped. */
	static Capability decode(Gson gson, String json)
	{
		if (!isCapability(gson, json))
		{
			return null;
		}
		JsonObject in = GroupCodec.object(gson, json, GroupCodec.MAX_PAYLOAD_CHARS);
		JsonElement a = in.get("a");
		boolean all = a != null && a.isJsonPrimitive() && a.getAsJsonPrimitive().isBoolean() && a.getAsBoolean();
		return new Capability(types(in.get("o")), all, types(in.get("n")), types(in.get("s")));
	}

	private static JsonArray codes(Set<GroupEvent.Type> types)
	{
		JsonArray a = new JsonArray();
		for (GroupEvent.Type t : types)
		{
			a.add(t.code);
		}
		return a;
	}

	private static Set<GroupEvent.Type> types(JsonElement e)
	{
		Set<GroupEvent.Type> out = EnumSet.noneOf(GroupEvent.Type.class);
		if (e == null || !e.isJsonArray())
		{
			return out;
		}
		for (JsonElement item : e.getAsJsonArray())
		{
			if (item.isJsonPrimitive() && item.getAsJsonPrimitive().isString())
			{
				GroupEvent.Type t = GroupEvent.Type.of(item.getAsString());
				if (t != null)
				{
					out.add(t);
				}
			}
		}
		return out;
	}

	private static Set<GroupEvent.Type> copy(Set<GroupEvent.Type> types)
	{
		return types.isEmpty() ? EnumSet.noneOf(GroupEvent.Type.class) : EnumSet.copyOf(types);
	}

	/** An empty capability map, for callers that start with none. */
	static Map<String, Capability> none()
	{
		return new HashMap<>();
	}
}
