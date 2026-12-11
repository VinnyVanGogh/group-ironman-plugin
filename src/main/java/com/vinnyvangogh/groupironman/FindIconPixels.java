package com.vinnyvangogh.groupironman;

import java.awt.image.BufferedImage;

/**
 * ItemManager hands out a blank picture while it loads; a chat icon registered from
 * it would stay blank for the session, so only a picture with something drawn is used.
 */
final class FindIconPixels
{
	private FindIconPixels()
	{
	}

	static boolean loaded(BufferedImage image)
	{
		if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0)
		{
			return false;
		}
		for (int y = 0; y < image.getHeight(); y++)
		{
			for (int x = 0; x < image.getWidth(); x++)
			{
				if ((image.getRGB(x, y) >>> 24) != 0)
				{
					return true;
				}
			}
		}
		return false;
	}
}
