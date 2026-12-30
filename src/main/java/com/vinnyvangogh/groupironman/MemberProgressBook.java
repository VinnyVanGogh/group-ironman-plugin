package com.vinnyvangogh.groupironman;

import com.google.gson.Gson;
import java.util.*;
import java.util.function.Consumer;

/**
 * What the group has told this client about each member's boss bests and quests/diaries, plus this member's own,
 * sent only when it changes. Thread-safe: party messages arrive on RuneLite's thread, the panel reads on the EDT.
 */
final class MemberProgressBook
{
	/** Most members kept, so a hostile sender cannot grow the maps with made-up names. */
	static final int MAX_MEMBERS = 100;

	private final Gson gson;
	private final Consumer<String> send;
	private final Map<String, PersonalBests> bests = new HashMap<>();
	private final Map<String, AchievementState> achievements = new HashMap<>();
	private PersonalBests sentBests;
	private AchievementState sentAchievements;

	MemberProgressBook(Gson gson, Consumer<String> send)
	{
		this.gson = gson;
		this.send = send;
	}

	/** Takes one party payload from {@code from}; false when it was not readable progress. */
	synchronized boolean receive(String from, String payload)
	{
		if (from == null)
		{
			return false;
		}
		PersonalBests b = MemberProgressCodec.decodeBests(gson, payload);
		if (b != null)
		{
			return keep(bests, from, b);
		}
		AchievementState a = MemberProgressCodec.decodeAchievements(gson, payload);
		return a != null && keep(achievements, from, a);
	}

	private static <T> boolean keep(Map<String, T> map, String name, T value)
	{
		if (!map.containsKey(name) && map.size() >= MAX_MEMBERS)
		{
			return false;
		}
		map.put(name, value);
		return true;
	}

	/** This member's own state: sends what differs from what was last sent. */
	synchronized void publish(PersonalBests mine, AchievementState ach)
	{
		if (mine != null && !mine.equals(sentBests))
		{
			sentBests = mine;
			send.accept(MemberProgressCodec.encode(gson, mine));
		}
		if (ach != null && !ach.equals(sentAchievements))
		{
			sentAchievements = ach;
			send.accept(MemberProgressCodec.encode(gson, ach));
		}
	}

	/** A new party member or a rejoin: send everything again. */
	synchronized void resendAll()
	{
		sentBests = null;
		sentAchievements = null;
	}

	synchronized AchievementState achievements(String member)
	{
		return achievements.get(member);
	}

	synchronized java.util.Set<String> achievementMembers()
	{
		return new java.util.TreeSet<>(achievements.keySet());
	}

	synchronized Map<String, PersonalBests> allBests()
	{
		return Collections.unmodifiableMap(new HashMap<>(bests));
	}
}
