package com.vinnyvangogh.groupironman;

import java.util.*;

/**
 * One member's collection log, page by page: the item ids they hold on each page they have opened, and when they
 * last opened one. Merged page by page, so a page read later replaces only itself. Bounded against a hostile sender.
 */
final class ClogPages
{
	static final ClogPages EMPTY = new ClogPages(Collections.emptyMap(), 0);
	static final int MAX_PAGES = 400;
	static final int MAX_IDS = 2000;
	static final int MAX_NAME = 48;

	private final Map<String, int[]> pages;
	private final long lastRead;

	private ClogPages(Map<String, int[]> pages, long lastRead)
	{
		this.pages = pages;
		this.lastRead = lastRead;
	}

	/** This with {@code page} replaced by {@code ids} (sorted, deduped, capped); this when the page is unusable. */
	ClogPages with(String page, int[] ids, long at)
	{
		if (page == null || page.isEmpty() || ids == null || (!pages.containsKey(page) && pages.size() >= MAX_PAGES))
		{
			return this;
		}
		String name = page.length() > MAX_NAME ? page.substring(0, MAX_NAME) : page;
		int[] clean = Arrays.stream(ids).filter(i -> i > 0).sorted().distinct().limit(MAX_IDS).toArray();
		Map<String, int[]> next = new TreeMap<>(pages);
		next.put(name, clean);
		return new ClogPages(next, Math.max(lastRead, at));
	}

	long lastRead()
	{
		return lastRead;
	}

	boolean isEmpty()
	{
		return pages.isEmpty();
	}

	Map<String, int[]> pages()
	{
		return Collections.unmodifiableMap(pages);
	}

	/** Items held across every page read so far. */
	int obtained()
	{
		return pages.values().stream().mapToInt(a -> a.length).sum();
	}

	@Override
	public boolean equals(Object o)
	{
		if (!(o instanceof ClogPages))
		{
			return false;
		}
		ClogPages c = (ClogPages) o;
		if (lastRead != c.lastRead || !pages.keySet().equals(c.pages.keySet()))
		{
			return false;
		}
		return pages.entrySet().stream().allMatch(e -> Arrays.equals(e.getValue(), c.pages.get(e.getKey())));
	}

	@Override
	public int hashCode()
	{
		return Objects.hash(pages.keySet(), lastRead);
	}
}
