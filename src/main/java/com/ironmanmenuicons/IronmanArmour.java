package com.ironmanmenuicons;

import com.google.common.collect.ImmutableMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.runelite.api.Player;
import net.runelite.api.PlayerComposition;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.kit.KitType;

/**
 * Recognises account types from ironman armour. Each set can only be obtained by its own account type, and is taken
 * away or swapped when a player changes mode.
 */
final class IronmanArmour
{
	private static final KitType[] SLOTS = {KitType.HEAD, KitType.TORSO, KitType.LEGS, KitType.HANDS};

	private static final Map<Integer, AccountType> TYPES = ImmutableMap.<Integer, AccountType>builder()
		.put(ItemID.IRONMAN_HELM, AccountType.IRONMAN)
		.put(ItemID.IRONMAN_PLATEBODY, AccountType.IRONMAN)
		.put(ItemID.IRONMAN_PLATELEGS, AccountType.IRONMAN)
		.put(ItemID.ULTIMATE_IRONMAN_HELM, AccountType.ULTIMATE_IRONMAN)
		.put(ItemID.ULTIMATE_IRONMAN_PLATEBODY, AccountType.ULTIMATE_IRONMAN)
		.put(ItemID.ULTIMATE_IRONMAN_PLATELEGS, AccountType.ULTIMATE_IRONMAN)
		.put(ItemID.HARDCORE_IRONMAN_HELM, AccountType.HARDCORE_IRONMAN)
		.put(ItemID.HARDCORE_IRONMAN_PLATEBODY, AccountType.HARDCORE_IRONMAN)
		.put(ItemID.HARDCORE_IRONMAN_PLATELEGS, AccountType.HARDCORE_IRONMAN)
		.put(ItemID.GROUP_IRONMAN_HELM, AccountType.GROUP_IRONMAN)
		.put(ItemID.GROUP_IRONMAN_PLATEBODY02, AccountType.GROUP_IRONMAN)
		.put(ItemID.GROUP_IRONMAN_PLATEBODY03, AccountType.GROUP_IRONMAN)
		.put(ItemID.GROUP_IRONMAN_PLATEBODY04, AccountType.GROUP_IRONMAN)
		.put(ItemID.GROUP_IRONMAN_PLATEBODY05, AccountType.GROUP_IRONMAN)
		.put(ItemID.GROUP_IRONMAN_PLATELEGS, AccountType.GROUP_IRONMAN)
		.put(ItemID.GROUP_IRONMAN_GLOVES, AccountType.GROUP_IRONMAN)
		.put(ItemID.HARDCORE_GROUP_IRONMAN_HELM, AccountType.HARDCORE_GROUP_IRONMAN)
		.put(ItemID.HARDCORE_GROUP_IRONMAN_PLATEBODY02, AccountType.HARDCORE_GROUP_IRONMAN)
		.put(ItemID.HARDCORE_GROUP_IRONMAN_PLATEBODY03, AccountType.HARDCORE_GROUP_IRONMAN)
		.put(ItemID.HARDCORE_GROUP_IRONMAN_PLATEBODY04, AccountType.HARDCORE_GROUP_IRONMAN)
		.put(ItemID.HARDCORE_GROUP_IRONMAN_PLATEBODY05, AccountType.HARDCORE_GROUP_IRONMAN)
		.put(ItemID.HARDCORE_GROUP_IRONMAN_PLATELEGS, AccountType.HARDCORE_GROUP_IRONMAN)
		.put(ItemID.HARDCORE_GROUP_IRONMAN_GLOVES, AccountType.HARDCORE_GROUP_IRONMAN)
		.put(ItemID.GROUP_IRONMAN_HELM_UNRANKED, AccountType.UNRANKED_GROUP_IRONMAN)
		.put(ItemID.GROUP_IRONMAN_PLATEBODY02_UNRANKED, AccountType.UNRANKED_GROUP_IRONMAN)
		.put(ItemID.GROUP_IRONMAN_PLATEBODY03_UNRANKED, AccountType.UNRANKED_GROUP_IRONMAN)
		.put(ItemID.GROUP_IRONMAN_PLATEBODY04_UNRANKED, AccountType.UNRANKED_GROUP_IRONMAN)
		.put(ItemID.GROUP_IRONMAN_PLATEBODY05_UNRANKED, AccountType.UNRANKED_GROUP_IRONMAN)
		.put(ItemID.GROUP_IRONMAN_PLATELEGS_UNRANKED, AccountType.UNRANKED_GROUP_IRONMAN)
		.put(ItemID.GROUP_IRONMAN_GLOVES_UNRANKED, AccountType.UNRANKED_GROUP_IRONMAN)
		.build();

	private IronmanArmour()
	{
	}

	/**
	 * @return the account type shown by the player's armour, or null if they are not wearing any ironman armour
	 */
	@Nullable
	static AccountType getType(Player player)
	{
		PlayerComposition composition = player.getPlayerComposition();
		if (composition == null)
		{
			return null;
		}

		for (KitType slot : SLOTS)
		{
			AccountType type = TYPES.get(composition.getEquipmentId(slot));
			if (type != null)
			{
				return type;
			}
		}
		return null;
	}
}
