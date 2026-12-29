package com.ironmanmenuicons;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.runelite.client.util.Text;

/**
 * Text handling for player names in menu entries.
 */
final class MenuTargets
{
	/**
	 * The menu's width is fixed when it opens. These trailing spaces keep room for an icon that arrives later.
	 */
	static final String ICON_SPACE = "     ";

	private static final Pattern TAG = Pattern.compile("<[^<>]*>");
	private static final String USE_ON_SEPARATOR = "->";

	private MenuTargets()
	{
	}

	/**
	 * Converts a name, with or without tags, to a form that is equal for equal players.
	 */
	static String toKey(String name)
	{
		return Text.toJagexName(Text.removeTags(name)).toLowerCase(Locale.ENGLISH);
	}

	/**
	 * Puts the icon directly before the player's name, as chat does.
	 *
	 * @return the new target, or the same target if it already has an ironman icon or does not contain the name
	 */
	static String addIcon(String target, String playerName, AccountType type)
	{
		if (AccountType.fromText(target) != null)
		{
			return target;
		}

		// Blank out tags without moving anything, so a player called "col" is not found inside <col=ffffff>
		StringBuilder visible = new StringBuilder(target);
		Matcher matcher = TAG.matcher(target);
		while (matcher.find())
		{
			for (int i = matcher.start(); i < matcher.end(); i++)
			{
				visible.setCharAt(i, '\0');
			}
		}

		// "Rune scimitar -> Player": only look at the part after the arrow
		int separator = visible.lastIndexOf(USE_ON_SEPARATOR);
		int from = separator == -1 ? 0 : separator + USE_ON_SEPARATOR.length();
		int index = normalizeSpaces(visible.toString()).indexOf(normalizeSpaces(playerName), from);
		if (index == -1)
		{
			return target;
		}
		return target.substring(0, index) + type.getIconTag() + target.substring(index);
	}

	/**
	 * Undoes {@link #addIcon}.
	 */
	static String removeIcon(String target)
	{
		AccountType type = AccountType.fromText(target);
		return type == null ? target : target.replace(type.getIconTag(), "");
	}

	static String reserveSpace(String target)
	{
		return target.endsWith(ICON_SPACE) ? target : target + ICON_SPACE;
	}

	static String releaseSpace(String target)
	{
		return target.endsWith(ICON_SPACE) ? target.substring(0, target.length() - ICON_SPACE.length()) : target;
	}

	private static String normalizeSpaces(String text)
	{
		return text.replace('\u00A0', ' ');
	}
}
