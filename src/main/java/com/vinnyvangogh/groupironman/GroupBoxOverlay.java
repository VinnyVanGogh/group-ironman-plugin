package com.vinnyvangogh.groupironman;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.LayoutableRenderableEntity;
import net.runelite.client.ui.overlay.components.PanelComponent;

/**
 * The combined group box: who is online and on which world, then the latest
 * events. Off by default ("Group box"). Online is what the game's Group channel
 * shows, plugin or not ({@link GamePresence}), and members heard from in the
 * last three minutes ({@link Presence}) unless the game says they left.
 */
final class GroupBoxOverlay extends OverlayPanel
{
	static final long REFRESH_MS = 600L;
	private final ToastQueue toasts;
	private final GroupIronmanConfig config;
	private final GroupService group;
	private final Supplier<EasterEggs.Settings> eggs;
	private final BoxIcons.Source icons;
	private volatile long builtAt;
	private List<LayoutableRenderableEntity> cached;

	GroupBoxOverlay(ToastQueue toasts, GroupIronmanConfig config, GroupService group,
		Supplier<EasterEggs.Settings> eggs, BoxIcons.Source icons)
	{
		this.toasts = toasts;
		this.config = config;
		this.group = group;
		this.eggs = eggs;
		this.icons = icons;
		setPosition(OverlayPosition.TOP_LEFT);
		OverlayStyle.frame(panelComponent, OverlayStyle.WIDTH);
	}

	/** One recent event, already worded; the colour is the member's name's. */
	static final class EventLine
	{
		final BoxText.Line line;
		final Color colour;

		EventLine(BoxText.Line line, Color colour)
		{
			this.line = line;
			this.colour = colour;
		}
	}

	void invalidate()
	{
		builtAt = 0;
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		return render(graphics, System.currentTimeMillis());
	}

	Dimension render(Graphics2D graphics, long now)
	{
		if (!config.overlayGroupBox())
		{
			return null;
		}
		if (cached != null && now >= builtAt && now - builtAt < REFRESH_MS)
		{
			panelComponent.getChildren().addAll(cached);
			return super.render(graphics);
		}
		Map<String, MemberStats> stats = group.roster().onlineStats(now);
		Map<String, Integer> online = GamePresence.othersOnline(stats, group.presence(), group.self());
		EasterEggs.Settings egg = eggs.get();
		BoxSize size = config.overlayGroupBoxSize();
		boolean pictures = config.overlayGroupBoxIcons();
		BoxTimes times = config.overlayGroupBoxTimes();
		List<EventLine> events = new ArrayList<>();
		for (GroupEvent event : BoxText.newest(toasts.recent(ToastQueue.MAX_KEPT), config.overlayGroupBoxEvents()))
		{
			BoxText.Line line = BoxText.format(event, group.lookup, size, pictures, times, now);
			events.add(new EventLine(new BoxText.Line(line.icon, line.member,
				EasterEggs.tagged(line.detail, event, egg), line.ago), new Color(event.type.category.colour)));
		}
		Map<String, String> pets = new HashMap<>();
		stats.forEach((k, v) -> pets.put(k, v.status().pet()));
		String empty = EmptyBox.CLASSIC;
		if (online.isEmpty())
		{
			Map<String, LastSeen> seen = group.roster().lastSeen();
			seen.remove(group.self());
			String latest = events.isEmpty() ? null
				: events.get(0).line.member + ": " + events.get(0).line.detail;
			empty = EmptyBox.pick(config.overlayGroupBoxEmpty(), ZonedDateTime.now(), now, seen, latest,
				now / EmptyBox.ROTATE_MS);
		}
		build(panelComponent, online, group.roster().activities(now), pets, events, size, icons, empty);
		cached = new ArrayList<>(panelComponent.getChildren());
		OverlayStyle.frame(panelComponent, width(cached, graphics, size));
		builtAt = now;
		return super.render(graphics);
	}

	/** Horizontal padding {@link OverlayStyle#frame} puts around the blocks. */
	static final int PADDING = 16;

	/**
	 * The box's width: the size's own, grown so the longest line fits whole, but no wider than the size's
	 * {@link BoxSize#maxWidth}; a line longer than that wraps.
	 */
	static int width(List<LayoutableRenderableEntity> kids, Graphics2D g, BoxSize size)
	{
		int want = size.width;
		for (LayoutableRenderableEntity kid : kids)
		{
			if (kid instanceof OverlayStyle.Block)
			{
				want = Math.max(want, ((OverlayStyle.Block) kid).natural(g) + PADDING);
			}
		}
		return Math.min(want, size.maxWidth());
	}

	static void build(PanelComponent panel, Map<String, Integer> online, Map<String, ActivityState> activities,
		List<EventLine> events, BoxSize size, BoxIcons.Source icons)
	{
		build(panel, online, activities, Collections.emptyMap(), events, size, icons, EmptyBox.CLASSIC);
	}

	/**
	 * The box's content: who is online and where, what they are doing (formatted when the
	 * state arrived, not here: this runs every frame), then the latest events.
	 */
	static void build(PanelComponent panel, Map<String, Integer> online, Map<String, ActivityState> activities,
		Map<String, String> pets, List<EventLine> events, BoxSize size, BoxIcons.Source icons, String empty)
	{
		List<LayoutableRenderableEntity> kids = panel.getChildren();
		kids.add(new OverlayStyle.Header("Group", online.isEmpty() ? "" : online.size() + " online",
			OverlayStyle.ACCENT));
		if (online.isEmpty())
		{
			kids.add(new OverlayStyle.Row(empty, OverlayStyle.MUTED).lines(4).scale(size.fontScale));
		}
		for (Map.Entry<String, Integer> e : online.entrySet())
		{
			int world = e.getValue();
			kids.add(new OverlayStyle.Row(e.getKey(), OverlayStyle.TEXT).dot(OverlayStyle.ONLINE)
				.right(world > 0 ? "W" + world : "", OverlayStyle.MUTED).scale(size.fontScale));
			String pet = pets.get(e.getKey());
			if (pet != null && !pet.isEmpty())
			{
				kids.add(new OverlayStyle.Row("Pet: " + pet, OverlayStyle.MUTED).indent(12).lines(2).scale(size.fontScale));
			}
			ActivityState a = activities.get(e.getKey());
			if (a != null)
			{
				kids.add(new OverlayStyle.Row(a.overlayLine(), OverlayStyle.ACCENT).indent(12).lines(2).scale(size.fontScale));
			}
		}
		if (!events.isEmpty())
		{
			kids.add(new OverlayStyle.Rule());
		}
		for (EventLine event : events)
		{
			kids.add(new OverlayStyle.EventRow(event.line, event.colour, size.fontScale, icons));
		}
	}
}
