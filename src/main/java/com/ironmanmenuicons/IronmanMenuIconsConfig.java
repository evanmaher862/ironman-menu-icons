package com.ironmanmenuicons;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup(IronmanMenuIconsConfig.GROUP)
public interface IronmanMenuIconsConfig extends Config
{
	String GROUP = "ironmanmenuicons";

	@ConfigItem(
		keyName = "hiscoreLookup",
		name = "Look up on hiscores",
		description = "When you right-click a player whose icon has not been seen in chat, look up their name"
			+ "<br>on the official Old School RuneScape hiscores. Turn off to only use icons seen in chat."
	)
	default boolean hiscoreLookup()
	{
		return true;
	}
}
