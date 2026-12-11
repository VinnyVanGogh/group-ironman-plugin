package com.vinnyvangogh.groupironman;

import java.util.HashMap;
import java.util.Map;
import java.util.function.IntUnaryOperator;

/**
 * The chat icon for each item in a {@code ::find} answer. Chat icons live in the
 * game's mod-icon table for the whole session, so each item is registered once,
 * and no more than {@code cap} are ever registered; past that the answer falls
 * back to plain text. Client thread only.
 */
final class FindChatIcons
{
	static final int DEFAULT_CAP = 200;

	private final IntUnaryOperator registrar;
	private final int cap;
	private final Map<Integer, Integer> registered = new HashMap<>();

	/** {@code registrar} registers the item's picture and returns its chat icon index, or -1 when it cannot. */
	FindChatIcons(IntUnaryOperator registrar, int cap)
	{
		this.registrar = registrar;
		this.cap = cap;
	}

	/** "&lt;img=N&gt; " for the item, or "" when it has no icon (cap reached, picture not ready). */
	String tag(int itemId)
	{
		Integer known = registered.get(itemId);
		if (known == null)
		{
			if (registered.size() >= cap)
			{
				return "";
			}
			int index = registrar.applyAsInt(itemId);
			if (index < 0)
			{
				return "";
			}
			registered.put(itemId, index);
			known = index;
		}
		return "<img=" + known + "> ";
	}

	int size()
	{
		return registered.size();
	}
}
