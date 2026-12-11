package com.vinnyvangogh.groupironman;

import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import net.runelite.api.MenuAction;
import net.runelite.client.ui.overlay.OverlayMenuEntry;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayUtil;

/**
 * The optional {@code ::find} panel: the same answer as the chat lines, with
 * the item pictures, for {@code findOverlaySeconds} or until Shift + right-click
 * Dismiss. Draws only what {@link FindOverlayState} says is visible.
 */
final class FindOverlay extends OverlayPanel
{
	static final String DISMISS = "Dismiss";

	private final FindOverlayState state;
	private final GroupIronmanConfig config;
	private final IntFunction<BufferedImage> pictures;
	private final Supplier<String> self;

	FindOverlay(FindOverlayState state, GroupIronmanConfig config, IntFunction<BufferedImage> pictures,
		Supplier<String> self)
	{
		this.state = state;
		this.config = config;
		this.pictures = pictures;
		this.self = self;
		setPosition(config.overlayPosition().position);
		OverlayStyle.frame(panelComponent, OverlayStyle.BANNER_WIDTH);
		getMenuEntries().add(new OverlayMenuEntry(MenuAction.RUNELITE_OVERLAY, DISMISS, "Find results"));
	}

	void reposition()
	{
		setPosition(config.overlayPosition().position);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		long now = System.currentTimeMillis();
		long duration = TimeUnit.SECONDS.toMillis(config.findOverlaySeconds());
		int rows = config.findOverlayRows();
		List<GroupSearch.Hit> shown = state.visible(now, duration, rows);
		if (!config.findOverlay() || shown.isEmpty())
		{
			return null;
		}
		FindStyle words = new FindStyle(self.get(), null, null, null, null, null, null);
		panelComponent.getChildren().add(new OverlayStyle.Header("Find " + FindCommand.plain(state.query()), "",
			OverlayStyle.ACCENT));
		for (GroupSearch.Hit h : shown)
		{
			panelComponent.getChildren().add(new HitRow(h, words.place(h), pictures.apply(h.itemId)));
		}
		int more = state.hidden(now, duration, rows);
		if (more > 0)
		{
			panelComponent.getChildren().add(new OverlayStyle.Row(more + " more, see the GIM Utilities panel",
				OverlayStyle.MUTED));
		}
		return super.render(graphics);
	}

	/** [picture] Item name, then where it is, muted, under it. */
	private static final class HitRow extends OverlayStyle.Block
	{
		private final GroupSearch.Hit hit;
		private final String place;
		private final BufferedImage picture;

		HitRow(GroupSearch.Hit hit, String place, BufferedImage picture)
		{
			this.hit = hit;
			this.place = place;
			this.picture = picture;
		}

		@Override
		int draw(Graphics2D g, int x, int y, int w)
		{
			FontMetrics fm = g.getFontMetrics();
			int size = fm.getHeight() * 2;
			int slot = size + 4;
			if (picture != null)
			{
				g.drawImage(picture, x, y, size, size, null);
			}
			String name = OverlayStyle.fit(hit.name, fm, w - slot);
			OverlayUtil.renderTextLocation(g, new net.runelite.api.Point(x + slot, y + fm.getAscent()), name,
				OverlayStyle.TEXT);
			OverlayUtil.renderTextLocation(g, new net.runelite.api.Point(x + slot, y + fm.getHeight() + fm.getAscent()),
				OverlayStyle.fit(place, fm, w - slot), OverlayStyle.MUTED);
			return size;
		}
	}
}
