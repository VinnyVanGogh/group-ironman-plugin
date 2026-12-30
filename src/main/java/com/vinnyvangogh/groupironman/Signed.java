package com.vinnyvangogh.groupironman;

import lombok.RequiredArgsConstructor;

/** What the group's signed records share: a version, when, who signed it, with which key, and the signature. */
@RequiredArgsConstructor
abstract class Signed
{
	final long version;
	final long at;
	final String by;
	final String byKey;
	final String signature;

	/** The text the signature covers. */
	abstract String canonical();

	boolean verify()
	{
		return version >= 1 && !by.isEmpty() && GroupSigner.verify(byKey, canonical(), signature);
	}

	/** Higher version wins, then later time, then signature, so every client settles on the same record. */
	boolean newerThan(Signed other)
	{
		if (other == null || version != other.version)
		{
			return other == null || version > other.version;
		}
		return at != other.at ? at > other.at : signature.compareTo(other.signature) > 0;
	}
}
