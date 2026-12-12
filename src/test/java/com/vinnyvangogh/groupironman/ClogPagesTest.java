package com.vinnyvangogh.groupironman;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class ClogPagesTest
{
	private static final Gson GSON = new Gson();
	private static final long DAY = CatchUp.DAY_MS;

	@Test
	public void pagesMergeAndAreBounded()
	{
		ClogPages p = ClogPages.EMPTY.with("Zulrah", new int[] {5, 3, 3, -1, 0}, 10).with("Vorkath", new int[] {9}, 5);
		assertEquals(3, p.obtained());
		assertEquals(10, p.lastRead());
		assertEquals(1, p.with("Zulrah", new int[] {7}, 20).pages().get("Zulrah").length);
		ClogPages full = ClogPages.EMPTY;
		for (int i = 0; i < ClogPages.MAX_PAGES + 50; i++)
		{
			full = full.with("p" + i, new int[] {1}, 1);
		}
		assertEquals(ClogPages.MAX_PAGES, full.pages().size());
		assertTrue(ClogPages.EMPTY.with("", new int[] {1}, 1).isEmpty());
	}

	@Test
	public void pageRoundTripsAndGarbageIsRejected()
	{
		String json = MemberProgressCodec.encodePage(GSON, "Zulrah", new int[] {3, 5}, 42);
		assertTrue(MemberProgressCodec.isProgress(json));
		ClogPages got = MemberProgressCodec.decodePage(GSON, json, ClogPages.EMPTY);
		assertEquals(2, got.obtained());
		assertEquals(42, got.lastRead());
		assertNull(MemberProgressCodec.decodePage(GSON, "{\"k\":\"clg\",\"n\":\"x\",\"t\":1,\"i\":5}", ClogPages.EMPTY));
		assertNull(MemberProgressCodec.decodePage(GSON, "{\"k\":\"clg\",\"n\":\"x\",\"t\":1,\"i\":[\"a\"]}",
			ClogPages.EMPTY));
		assertNull(MemberProgressCodec.decodePage(GSON, "not json", ClogPages.EMPTY));
	}

	@Test
	public void bookMergesPagesPerMemberAndSendsOnlyChanges()
	{
		List<String> sent = new ArrayList<>();
		MemberProgressBook book = new MemberProgressBook(GSON, sent::add);
		ClogPages mine = ClogPages.EMPTY.with("Zulrah", new int[] {1, 2}, 7);
		book.publishClog(mine);
		book.publishClog(mine);
		assertEquals(1, sent.size());
		book.resendAll();
		book.publishClog(mine);
		assertEquals(2, sent.size());
		book.receive("Ann", sent.get(0));
		book.receive("Ann", MemberProgressCodec.encodePage(GSON, "Vorkath", new int[] {4}, 9));
		assertEquals(3, book.clog("Ann").obtained());
		assertEquals(9, book.clog("Ann").lastRead());
		book.forget("Ann");
		assertNull(book.clog("Ann"));
	}

	@Test
	public void catchUpFollowsTheFreshnessRules()
	{
		long now = 100 * DAY;
		assertTrue(CatchUp.due(now, now - 1000, now - 1000, now - 6 * DAY).isEmpty());
		assertEquals(3, CatchUp.due(now, 0, 0, 0).size());
		assertEquals(1, CatchUp.due(now, now - 2 * DAY, now, now).size());
		assertEquals("Open your collection log", CatchUp.due(now, now, now, now - 8 * DAY).get(0));
		assertNotNull(ProgressView.EMPTY);
	}
}
