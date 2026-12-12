package com.vinnyvangogh.groupironman;

import java.awt.image.BufferedImage;
import net.runelite.client.util.ImageUtil;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

public class SidebarIconTest
{
	@Test
	public void packagedIconResourceLoads()
	{
		assertNotNull(GroupIronmanPlugin.class.getResourceAsStream(GroupIronmanPlugin.ICON_RESOURCE));
		BufferedImage raw = ImageUtil.loadImageResource(GroupIronmanPlugin.class, GroupIronmanPlugin.ICON_RESOURCE);
		assertNotNull(raw);
		assertEquals(48, raw.getWidth());
		assertEquals(48, raw.getHeight());
	}

	@Test
	public void sidebarIconIsSixteenBySixteen()
	{
		BufferedImage icon = GroupIronmanPlugin.icon();
		assertNotNull(icon);
		assertEquals(16, icon.getWidth());
		assertEquals(16, icon.getHeight());
	}
}
