package com.vinnyvangogh.groupironman;

import java.util.Map;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.experimental.Accessors;

/**
 * A member's bank as it was when they last closed it: item counts and when.
 * Tab-free and slot-free; see {@link ItemCounts}.
 */
@Getter
@Accessors(fluent = true)
@EqualsAndHashCode
final class BankSnapshot
{
	/** Epoch millis on the sender's clock when the bank was closed. */
	private final long takenAt;
	private final Map<Integer, Integer> items;

	BankSnapshot(long takenAt, Map<Integer, Integer> items)
	{
		this.takenAt = takenAt;
		this.items = ItemCounts.sorted(items);
	}
}
