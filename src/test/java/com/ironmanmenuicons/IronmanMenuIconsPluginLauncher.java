package com.ironmanmenuicons;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

/**
 * Starts RuneLite in developer mode with this plugin loaded.
 */
public class IronmanMenuIconsPluginLauncher
{
	@SuppressWarnings("unchecked")
	public static void main(String[] args) throws Exception
	{
		ExternalPluginManager.loadBuiltin(IronmanMenuIconsPlugin.class);
		RuneLite.main(args);
	}
}
