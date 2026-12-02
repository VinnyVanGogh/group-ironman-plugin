package com.vinnyvangogh.groupironman;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.image.BufferedImage;
import java.util.function.Consumer;
import javax.swing.Icon;
import javax.swing.ImageIcon;

/**
 * The Gear tab's small painted icons: a state dot and the editor's glyphs. Painted rather than loaded, so there
 * is no resource to ship and they follow the panel's colours.
 */
final class GearIcons
{
	static final int SIZE = 12;
	private static final Color INK = new Color(0xDC, 0xDC, 0xDC);

	/** What a glyph draws. */
	enum Glyph
	{
		PLUS, MINUS, CROSS, PENCIL, RESET, CART
	}

	private GearIcons()
	{
	}

	/** A filled circle: the line's state when there is no item picture. */
	static Icon dot(Color color)
	{
		return paint(g ->
		{
			g.setColor(color);
			g.fillOval(2, 2, SIZE - 4, SIZE - 4);
		});
	}

	static Icon glyph(Glyph glyph)
	{
		return paint(g ->
		{
			g.setColor(INK);
			g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			int m = SIZE / 2;
			switch (glyph)
			{
				case PLUS:
					g.drawLine(m, 2, m, SIZE - 2);
					// fall through: a plus is a minus with an upright
				case MINUS:
					g.drawLine(2, m, SIZE - 2, m);
					break;
				case CROSS:
					g.drawLine(3, 3, SIZE - 3, SIZE - 3);
					g.drawLine(SIZE - 3, 3, 3, SIZE - 3);
					break;
				case PENCIL:
					g.drawLine(3, SIZE - 3, SIZE - 3, 3);
					g.drawLine(2, SIZE - 2, 4, SIZE - 2);
					g.drawLine(SIZE - 5, 2, SIZE - 2, 5);
					break;
				case RESET:
					g.draw(new Arc2D.Double(2, 2, SIZE - 4, SIZE - 4, 60, 280, Arc2D.OPEN));
					g.drawPolyline(new int[] {m + 2, m + 3, m}, new int[] {1, 4, 5}, 3);
					break;
				default:
					g.drawPolyline(new int[] {1, 3, 4, SIZE - 2, SIZE - 1, 3}, new int[] {2, 2, 8, 8, 4, 4}, 6);
					g.fillOval(4, 9, 2, 2);
					g.fillOval(SIZE - 4, 9, 2, 2);
			}
		});
	}

	/** An icon from a paint routine, antialiased, {@link #SIZE} square. */
	private static Icon paint(Consumer<Graphics2D> paint)
	{
		BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		paint.accept(g);
		g.dispose();
		return new ImageIcon(image);
	}
}
