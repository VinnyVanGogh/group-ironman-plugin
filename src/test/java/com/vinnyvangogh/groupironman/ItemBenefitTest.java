package com.vinnyvangogh.groupironman;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** "Who benefits most": the order members come in and what each line says. */
public class ItemBenefitTest
{
	private static final int WHIP = 4151;
	private static final int BRONZE = 1321;
	private static final int DRAGON = 4587;
	private static final int DEFENDER = 12954;
	private static final int BONES = 526;

	/** Three weapons (slot 3), a shield-slot item and one that is not worn. Bonuses are attack, strength. */
	private static final ItemBenefit.Source SRC = new ItemBenefit.Source()
	{
		@Override
		public String name(int id)
		{
			return id == WHIP ? "Abyssal whip" : id == BRONZE ? "Bronze scimitar" : id == DRAGON ? "Dragon scimitar"
				: id == DEFENDER ? "Dragon defender" : "Bones";
		}

		@Override
		public int slot(int id)
		{
			return id == BONES ? -1 : id == DEFENDER ? 5 : 3;
		}

		@Override
		public int[] stats(int id)
		{
			return id == BONES ? new int[0] : id == WHIP ? new int[]{82, 82} : id == BRONZE ? new int[]{7, 6}
				: id == DRAGON ? new int[]{67, 66} : new int[]{25, 6};
		}

		@Override
		public Map<String, Integer> requirements(int id)
		{
			return id == WHIP ? Collections.singletonMap("Attack", 70) : Collections.emptyMap();
		}
	};

	private static ItemBenefit.Member member(String name, int attack, Integer... worn)
	{
		return new ItemBenefit.Member(name, Collections.singletonMap("Attack", attack), Arrays.asList(worn),
			Collections.emptyList());
	}

	private static List<String> whip(ItemBenefit.Member... members)
	{
		List<String> lines = ItemBenefit.lines(WHIP, SRC, Arrays.asList(members));
		assertEquals("Abyssal whip, best first:", lines.get(0));
		return lines.subList(1, lines.size());
	}

	@Test
	public void whoCanUseItComesFirstByGainThenWhoIsClosestThenWhoHasIt()
	{
		assertEquals(Arrays.asList(
			"Empty: can use it now, +164 vs an empty slot",
			"Bronze: can use it now, +151 vs Bronze scimitar",
			"Dragon: can use it now, +31 vs Dragon scimitar",
			"Near: needs 70 Attack, has 65",
			"Far: needs 70 Attack, has 40",
			"Owner: already has an equal or better one"),
			whip(member("Owner", 99, WHIP), member("Far", 40), member("Dragon", 99, DRAGON), member("Near", 65),
				member("Bronze", 75, BRONZE), member("Empty", 80, DEFENDER)));
	}

	@Test
	public void oneInTheInventoryCountsAsOwned()
	{
		Collection<Integer> none = Collections.emptyList();
		assertEquals(Collections.singletonList("A: already has an equal or better one"), whip(new ItemBenefit.Member("A",
			Collections.singletonMap("Attack", 99), none, Collections.singletonList(WHIP))));
	}

	@Test
	public void whatWasNeverSharedIsSaidAndNotGuessed()
	{
		ItemBenefit.Member noGear = new ItemBenefit.Member("NoGear", Collections.singletonMap("Attack", 99), null, null);
		ItemBenefit.Member noLevels = new ItemBenefit.Member("NoLevels", Collections.emptyMap(), Collections.emptyList(),
			Collections.emptyList());
		assertEquals(Arrays.asList("NoGear: can use it now, gear unknown", "Low: needs 70 Attack, has 1",
			"NoLevels: levels unknown"), whip(noLevels, member("Low", 1), noGear));
	}

	@Test
	public void aBetterItemInTheSlotIsNoGain()
	{
		assertEquals("A: already has an equal or better one",
			ItemBenefit.lines(BRONZE, SRC, Collections.singletonList(member("A", 99, DRAGON))).get(1));
	}

	@Test
	public void unknownRequirementsAreSaidSoTheListIsNotOverTrusted()
	{
		List<String> lines = ItemBenefit.lines(DEFENDER, SRC, Collections.singletonList(member("A", 1)));
		assertTrue(lines.get(2), lines.get(2).startsWith("Level requirements for this item are not known"));
	}

	@Test
	public void anItemWithNoStatsOrSlotGainsNothingAndIsNotCalledOwned()
	{
		assertEquals("A: can use it now, +0 vs an empty slot",
			ItemBenefit.lines(BONES, SRC, Collections.singletonList(member("A", 1, WHIP))).get(1));
	}
}
