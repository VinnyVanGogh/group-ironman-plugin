package com.vinnyvangogh.groupironman;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.runelite.api.Client;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.WorldType;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.OverlayUtil;

/**
 * Group members around you, in their Compare colour: a name above their head, an optional tile outline, and a dot on
 * the minimap. Like core Player Indicators for friends and clan, it reads the players the game already lists on your
 * world, and marks only those on the group's roster. Nothing is drawn in PvP worlds or the Wilderness.
 */
final class MemberPlayerOverlay extends Overlay
{
	/** Which of the two layers this instance draws. */
	enum Layer
	{
		SCENE,
		MINIMAP
	}

	private final GroupIronmanConfig config;
	private final Supplier<Map<Player, Color>> visible;
	private final Layer layer;

	MemberPlayerOverlay(GroupIronmanConfig config, Supplier<Map<Player, Color>> visible, Layer layer)
	{
		this.config = config;
		this.visible = visible;
		this.layer = layer;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(layer == Layer.SCENE ? OverlayLayer.ABOVE_SCENE : OverlayLayer.ABOVE_WIDGETS);
	}

	/** True where marking other players is off the table: a PvP world or the Wilderness. */
	static boolean suppressed(Collection<WorldType> worldTypes, boolean inWilderness)
	{
		return inWilderness || WorldType.isPvpWorld(worldTypes);
	}

	/** The colour to mark {@code name} in, or null when they are not on the roster (or are you). */
	static Color colourFor(Map<String, Color> roster, String name, String self)
	{
		return colourForKey(roster, name, GroupMembers.key(self));
	}

	private static Color colourForKey(Map<String, Color> roster, String name, String selfKey)
	{
		String key = GroupMembers.key(name);
		return key.isEmpty() || key.equals(selfKey) ? null : roster.get(key);
	}

	/** Client thread, once per tick: group members currently in the scene, or empty when hidden or suppressed. */
	static Map<Player, Color> snapshot(Client client, GroupIronmanConfig config, Map<String, Color> roster)
	{
		if (!(config.memberNames() || config.memberOutline() || config.memberMinimapDots())
			|| roster.isEmpty() || client.getTopLevelWorldView() == null
			|| suppressed(client.getWorldType(), client.getVarbitValue(VarbitID.INSIDE_WILDERNESS) != 0))
		{
			return Collections.emptyMap();
		}
		Player me = client.getLocalPlayer();
		String self = me == null ? "" : GroupMembers.key(me.getName());
		Map<Player, Color> out = null;
		for (Player p : client.getTopLevelWorldView().players())
		{
			Color c = p == null || p == me ? null : colourForKey(roster, p.getName(), self);
			if (c != null)
			{
				if (out == null)
				{
					out = new IdentityHashMap<>(4);
				}
				out.put(p, c);
			}
		}
		return out == null ? Collections.emptyMap() : out;
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		Map<Player, Color> found = visible.get();
		if (found.isEmpty())
		{
			return null;
		}
		boolean names = layer == Layer.SCENE && config.memberNames();
		boolean outline = layer == Layer.SCENE && config.memberOutline();
		boolean dots = layer == Layer.MINIMAP && config.memberMinimapDots();
		if (!(names || outline || dots))
		{
			return null;
		}
		for (Map.Entry<Player, Color> e : found.entrySet())
		{
			Player p = e.getKey();
			Color c = e.getValue();
			if (dots)
			{
				Point at = p.getMinimapLocation();
				if (at != null)
				{
					OverlayUtil.renderMinimapLocation(graphics, at, c);
				}
			}
			if (outline)
			{
				Polygon tile = p.getCanvasTilePoly();
				if (tile != null)
				{
					OverlayUtil.renderPolygon(graphics, tile, c);
				}
			}
			if (names)
			{
				String name = p.getName();
				if (name != null)
				{
					OverlayUtil.renderActorOverlay(graphics, p, name, c);
				}
			}
		}
		return null;
	}
}
