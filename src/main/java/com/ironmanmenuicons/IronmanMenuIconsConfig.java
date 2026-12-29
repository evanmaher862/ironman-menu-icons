package com.ironmanmenuicons;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup(IronmanMenuIconsConfig.GROUP)
public interface IronmanMenuIconsConfig extends Config
{
	String GROUP = "ironmanmenuicons";
	String SAVE_PLAYERS = "savePlayers";

	@ConfigItem(
		keyName = "hiscoreLookup",
		name = "Look up on hiscores",
		description = "When you right-click a player whose icon has not been seen in chat, look up their name"
			+ "<br>on the official Old School RuneScape hiscores. Turn off to only use chat, armour and remembered players.",
		position = 1
	)
	default boolean hiscoreLookup()
	{
		return true;
	}

	@ConfigItem(
		keyName = SAVE_PLAYERS,
		name = "Remember ironmen",
		description = "Save the names of ironmen on this computer, so their icons appear right away next time."
			+ "<br>Turning this off deletes the saved names.",
		position = 2
	)
	default boolean savePlayers()
	{
		return true;
	}
}
