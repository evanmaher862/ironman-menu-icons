package com.ironmanmenuicons;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.annotation.Nullable;
import lombok.Getter;
import net.runelite.api.IconID;

/**
 * The ironman account types, with the icon the game shows for each one in chat.
 */
@Getter
enum AccountType
{
	IRONMAN(IconID.IRONMAN),
	ULTIMATE_IRONMAN(IconID.ULTIMATE_IRONMAN),
	HARDCORE_IRONMAN(IconID.HARDCORE_IRONMAN),
	GROUP_IRONMAN(IconID.GROUP_IRONMAN),
	HARDCORE_GROUP_IRONMAN(IconID.HARDCORE_GROUP_IRONMAN),
	UNRANKED_GROUP_IRONMAN(IconID.UNRANKED_GROUP_IRONMAN);

	private static final Pattern IMAGE_TAG = Pattern.compile("<img=\\d+>");

	private final String iconTag;

	AccountType(IconID icon)
	{
		this.iconTag = icon.toString();
	}

	/**
	 * Finds the ironman icon in text such as a chat sender's name.
	 *
	 * @return the account type, or null if the text has no ironman icon
	 */
	@Nullable
	static AccountType fromText(String text)
	{
		Matcher matcher = IMAGE_TAG.matcher(text);
		while (matcher.find())
		{
			for (AccountType type : values())
			{
				if (type.iconTag.equals(matcher.group()))
				{
					return type;
				}
			}
		}
		return null;
	}

	boolean isGroup()
	{
		return this == GROUP_IRONMAN || this == HARDCORE_GROUP_IRONMAN || this == UNRANKED_GROUP_IRONMAN;
	}

	static boolean hasAnyIcon(String text)
	{
		return IMAGE_TAG.matcher(text).find();
	}
}
