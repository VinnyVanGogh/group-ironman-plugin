package com.vinnyvangogh.groupironman;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;

/**
 * The panel's Location tab: one card per member with world, area, distance from you and time online, from the
 * position members already share with their stats. A click centres the in-game world map on the member (once it
 * is open: a plugin cannot open it); the right-click menu also asks the Shortest Path plugin for a route there.
 */
final class LocationTab
{
	/** What a row's click and menu do; both are only requests to the client or another plugin. */
	interface Actions
	{
		default void showOnMap(String member, int x, int y, int plane)
		{
		}

		default void walkTo(int x, int y, int plane)
		{
		}
	}

	private final Actions actions;

	LocationTab(Actions actions)
	{
		this.actions = actions;
	}

	void draw(JPanel tab, List<LocationRows.Row> rows, long now)
	{
		if (rows.isEmpty())
		{
			tab.add(GroupIronmanPanel.heading("No members yet."));
			tab.add(GroupIronmanPanel.text("Members' locations show here once they turn on 'Share stats'.",
				GroupIronmanPanel.MUTED));
			return;
		}
		for (LocationRows.Row r : rows)
		{
			tab.add(row(r, now));
		}
		tab.add(GroupIronmanPanel.text("Click a member to centre the world map on them; right-click for a route.",
			GroupIronmanPanel.MUTED));
	}

	private JComponent row(LocationRows.Row r, long now)
	{
		JPanel card = Ui.card();
		JLabel name = Ui.label(r.name + (r.you ? " (you)" : ""), FontManager.getRunescapeBoldFont(),
			r.online ? Color.WHITE : GroupIronmanPanel.MUTED);
		card.add(name);
		card.add(GroupIronmanPanel.text(line(r, now), r.online ? ColorScheme.PROGRESS_COMPLETE_COLOR
			: GroupIronmanPanel.MUTED));
		if (r.hasPosition())
		{
			card.setToolTipText("Show " + r.name + " on the world map");
			card.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
			JPopupMenu menu = new JPopupMenu();
			menu.add(item("Show on world map", () -> actions.showOnMap(r.name, r.x, r.y, r.plane)));
			if (!r.you)
			{
				menu.add(item("Walk here (Shortest Path)", () -> actions.walkTo(r.x, r.y, r.plane)));
			}
			card.setComponentPopupMenu(menu);
			card.addMouseListener(new MouseAdapter()
			{
				@Override
				public void mouseClicked(MouseEvent e)
				{
					if (SwingUtilities.isLeftMouseButton(e))
					{
						actions.showOnMap(r.name, r.x, r.y, r.plane);
					}
				}
			});
		}
		return card;
	}

	private static JMenuItem item(String text, Runnable action)
	{
		JMenuItem item = new JMenuItem(text);
		item.addActionListener(e -> action.run());
		return item;
	}

	/** "W302 · Lumbridge · 14 tiles · online 1h 5m", "Location hidden", or "Offline". */
	static String line(LocationRows.Row r, long now)
	{
		if (!r.online)
		{
			return "Offline";
		}
		List<String> parts = new ArrayList<>();
		if (r.world > 0)
		{
			parts.add("W" + r.world);
		}
		if (r.hidden)
		{
			parts.add("Location hidden");
		}
		else if (!r.area.isEmpty())
		{
			parts.add(r.area);
		}
		if (!r.you && r.distance >= 0)
		{
			parts.add(r.distance == 1 ? "1 tile" : r.distance + " tiles");
		}
		if (!r.you && r.since > 0)
		{
			parts.add("online " + span(now - r.since));
		}
		return parts.isEmpty() ? "Online" : String.join(" · ", parts);
	}

	/** "45s", "12m", "1h 5m". */
	static String span(long ms)
	{
		long m = Math.max(0, ms) / 60_000L;
		if (m < 1)
		{
			return Math.max(0, ms) / 1000 + "s";
		}
		return m < 60 ? m + "m" : m / 60 + "h " + m % 60 + "m";
	}
}
