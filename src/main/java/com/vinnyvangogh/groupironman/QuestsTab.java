package com.vinnyvangogh.groupironman;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import javax.swing.ButtonGroup;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JToggleButton;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;

/**
 * The panel's Quests tab: what the game's quest tab holds, for every member side by side. Sub-pills pick Quests
 * (done, started, not started), Achievement diaries (tiers per area), Collection log (slots, new this week) and
 * Combat tasks (points and tier). Each grid has one column per member; a row's tooltip names who is missing it.
 * Reads only what members already share under "Share group events".
 */
final class QuestsTab
{
	static final String[] SECTIONS = {"Quests", "Diaries", "Collection log", "Combat tasks"};
	private static final Color DONE = new Color(0x3A, 0x9A, 0x4A);
	private static final Color STARTED = new Color(0xC8, 0xA0, 0x2A);
	private static final Color NOT = new Color(0xB0, 0x2E, 0x26);
	private static final Color NONE = new Color(0x55, 0x55, 0x55);
	/** The focused member's column, picked by a click on their quest or diary orb. */
	private static final Color FOCUS = new Color(0xFF, 0xE0, 0x4A);
	private static final int MAX_ROWS = 200;
	static final int CELL = 13;

	private final Runnable redraw;
	private final java.util.Map<String, JToggleButton> buttons = new java.util.HashMap<>();
	private String section = SECTIONS[0];
	private boolean missingOnly;
	/** The member whose orb opened the tab: their column is marked, they lead the totals. */
	private String focus;

	QuestsTab(Runnable redraw)
	{
		this.redraw = redraw;
	}

	/** Opens a section with a member marked; null keeps the current section. */
	void focus(String member, String sectionName)
	{
		focus = member;
		JToggleButton b = sectionName == null ? null : buttons.get(sectionName);
		if (b != null)
		{
			section = sectionName;
			b.setSelected(true);
		}
	}

	String section()
	{
		return section;
	}

	/** The pills and the "Missing only" switch, kept above the content. */
	JComponent controls()
	{
		JPanel pills = new JPanel(new GridLayout(0, 2, 2, 2));
		pills.setBorder(new EmptyBorder(4, 0, 4, 0));
		ButtonGroup group = new ButtonGroup();
		for (String s : SECTIONS)
		{
			JToggleButton b = Ui.toggle(s, s.equals(section), 2);
			b.addActionListener(e ->
			{
				section = s;
				redraw.run();
			});
			group.add(b);
			pills.add(b);
			buttons.put(s, b);
		}
		JToggleButton missing = Ui.toggle("Missing only", missingOnly, 2);
		missing.setToolTipText("Only quests someone in the group has not finished");
		missing.addActionListener(e ->
		{
			missingOnly = missing.isSelected();
			redraw.run();
		});
		pills.add(missing);
		return pills;
	}

	void draw(JPanel tab, ProgressView p, List<String> members, Collection<String> quests, List<GroupEvent> feed,
		String query, long now)
	{
		if (members.isEmpty())
		{
			tab.add(GroupIronmanPanel.heading("Nothing shared yet."));
			tab.add(GroupIronmanPanel.text("Quests, diaries, collection log and combat tasks show here once members"
				+ " turn on 'Share group events'.", GroupIronmanPanel.MUTED));
			return;
		}
		switch (section)
		{
			case "Diaries":
				grid(tab, members, QuestBoard.diaries(p, members, query), true);
				break;
			case "Collection log":
				totals(tab, QuestBoard.totals(p, members, feed, now), true);
				break;
			case "Combat tasks":
				totals(tab, QuestBoard.totals(p, members, feed, now), false);
				break;
			default:
				grid(tab, members, QuestBoard.quests(p, members, quests, query, missingOnly), false);
				break;
		}
	}

	private void grid(JPanel tab, List<String> members, List<QuestBoard.Row> rows, boolean diaries)
	{
		tab.add(row(header(members), "", null));
		if (rows.isEmpty())
		{
			tab.add(GroupIronmanPanel.text("Nothing matches.", GroupIronmanPanel.MUTED));
			return;
		}
		int shown = 0;
		for (QuestBoard.Row r : rows)
		{
			if (shown++ >= MAX_ROWS)
			{
				tab.add(GroupIronmanPanel.text((rows.size() - MAX_ROWS) + " more: search to narrow.",
					GroupIronmanPanel.MUTED));
				break;
			}
			List<String> missing = r.missing(members, diaries ? AchievementState.TIER_MASK : QuestBoard.DONE);
			String tip = r.label + (missing.isEmpty() ? "" : " · missing: " + String.join(", ", missing));
			tab.add(row(new Cells(r.values, diaries, focusIndex(members)), r.label, tip));
		}
		tab.add(GroupIronmanPanel.text(diaries ? "Each column is a member: easy, medium, hard, elite."
			: "Green done, gold started, red not started, grey not shared.", GroupIronmanPanel.MUTED));
	}

	private int focusIndex(List<String> members)
	{
		for (int i = 0; i < members.size(); i++)
		{
			if (members.get(i).equalsIgnoreCase(focus))
			{
				return i;
			}
		}
		return -1;
	}

	private JComponent header(List<String> members)
	{
		JPanel h = new JPanel(new GridLayout(1, members.size(), 0, 0));
		h.setOpaque(false);
		for (String m : members)
		{
			JLabel l = Ui.label(m.substring(0, Math.min(2, m.length())), FontManager.getRunescapeSmallFont(),
				m.equalsIgnoreCase(focus) ? FOCUS : ColorScheme.LIGHT_GRAY_COLOR);
			l.setToolTipText(m);
			l.setPreferredSize(new Dimension(CELL, CELL));
			h.add(l);
		}
		return h;
	}

	private static JComponent row(JComponent cells, String label, String tip)
	{
		JPanel row = new JPanel(new BorderLayout(4, 0));
		row.setOpaque(false);
		JLabel name = Ui.label(label, FontManager.getRunescapeSmallFont(), Color.WHITE);
		row.add(name, BorderLayout.CENTER);
		row.add(cells, BorderLayout.EAST);
		row.setToolTipText(tip);
		name.setToolTipText(tip);
		return row;
	}

	private void totals(JPanel tab, List<QuestBoard.Totals> all, boolean clog)
	{
		List<QuestBoard.Totals> ordered = new ArrayList<>(all);
		ordered.sort((a, b) -> Boolean.compare(!a.member.equalsIgnoreCase(focus), !b.member.equalsIgnoreCase(focus)));
		for (QuestBoard.Totals t : ordered)
		{
			JPanel card = Ui.card();
			card.add(Ui.label(t.member, FontManager.getRunescapeBoldFont(),
				t.member.equalsIgnoreCase(focus) ? FOCUS : Color.WHITE));
			if (clog)
			{
				boolean known = t.clogSlots >= 0 && t.clogTotal > 0;
				card.add(new Meter(known ? t.clogSlots : 0, known ? t.clogTotal : 0,
					known ? t.clogSlots + "/" + t.clogTotal : "Not read yet"));
				card.add(GroupIronmanPanel.text(t.clogNew == 1 ? "1 new slot this week" : t.clogNew
					+ " new slots this week", t.clogNew > 0 ? DONE : GroupIronmanPanel.MUTED));
				card.add(GroupIronmanPanel.text(t.clogRead <= 0 ? "Last read: never" : "Last read "
					+ new java.text.SimpleDateFormat("d MMM").format(new java.util.Date(t.clogRead)),
					GroupIronmanPanel.MUTED));
			}
			else
			{
				boolean known = t.caPoints >= 0;
				card.add(new Meter(Math.max(0, t.caTier), AchievementState.CA_TIERS.length - 1,
					!known ? "Not shared" : t.caPoints + " points" + (t.caTier < 0 ? "" : " · " + t.caTierName())));
			}
			tab.add(card);
		}
		tab.add(GroupIronmanPanel.text(clog ? "Slots count once a member has opened their collection log this"
			+ " session." : "Tier from the game's own point thresholds.", GroupIronmanPanel.MUTED));
	}

	/** One small mark per member: a dot for a quest, four pips (easy to elite) for a diary area. */
	static final class Cells extends JComponent
	{
		final int[] values;
		final boolean diaries;
		final int focus;

		Cells(int[] values, boolean diaries, int focus)
		{
			this.values = values;
			this.diaries = diaries;
			this.focus = focus;
			setPreferredSize(new Dimension(values.length * CELL, CELL));
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			for (int i = 0; i < values.length; i++)
			{
				int x = i * CELL;
				if (i == focus)
				{
					g2.setColor(FOCUS);
					g2.drawRect(x, 0, CELL - 1, CELL - 1);
				}
				int v = values[i];
				if (diaries)
				{
					for (int t = 0; t < 4; t++)
					{
						g2.setColor(v == QuestBoard.UNKNOWN ? NONE : (v & (1 << t)) != 0 ? DONE : NOT.darker());
						g2.fillRect(x + 2 + t * 2, 3, 1, CELL - 6);
					}
					continue;
				}
				g2.setColor(v == QuestBoard.DONE ? DONE : v == QuestBoard.STARTED ? STARTED
					: v == QuestBoard.NOT_STARTED ? NOT : NONE);
				g2.fillOval(x + 3, 3, CELL - 6, CELL - 6);
			}
			g2.dispose();
		}
	}

	/** A thin bar filled {@code value/max} with its figure on it. */
	static final class Meter extends JComponent
	{
		final int value;
		final int max;
		final String label;

		Meter(int value, int max, String label)
		{
			this.value = value;
			this.max = max;
			this.label = label;
			setPreferredSize(new Dimension(150, 14));
			setToolTipText(label);
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			int w = getWidth();
			g.setColor(ColorScheme.DARK_GRAY_COLOR);
			g.fillRect(0, 0, w, 14);
			if (max > 0)
			{
				g.setColor(DONE);
				g.fillRect(0, 0, (int) ((long) w * Math.min(value, max) / max), 14);
			}
			g.setFont(FontManager.getRunescapeSmallFont());
			g.setColor(Color.WHITE);
			g.drawString(label, 4, 11);
		}
	}
}
