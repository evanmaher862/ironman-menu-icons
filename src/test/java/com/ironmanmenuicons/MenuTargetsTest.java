package com.ironmanmenuicons;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import org.junit.Test;

public class MenuTargetsTest
{
	private static String add(String target, String name)
	{
		return MenuTargets.addIcon(target, name, AccountType.IRONMAN);
	}

	@Test
	public void putsIconBeforeName()
	{
		assertEquals("<col=ffffff><img=2>Zezima<col=ff00>  (level-126)",
			add("<col=ffffff>Zezima<col=ff00>  (level-126)", "Zezima"));
	}

	@Test
	public void handlesNonBreakingSpaces()
	{
		assertEquals("<col=ffffff><img=2>Iron\u00A0Bob", add("<col=ffffff>Iron\u00A0Bob", "Iron Bob"));
		assertEquals("<col=ffffff><img=2>Iron Bob", add("<col=ffffff>Iron Bob", "Iron\u00A0Bob"));
	}

	@Test
	public void doesNotMatchInsideTagsOrItemNames()
	{
		assertEquals("<col=ffffff><img=2>col", add("<col=ffffff>col", "col"));
		assertEquals("<col=ff9040>Rope</col> -> <col=ffffff><img=2>Rope", add("<col=ff9040>Rope</col> -> <col=ffffff>Rope", "Rope"));
	}

	@Test
	public void keepsClanRankAndNeverAddsTwice()
	{
		assertEquals("<img=77><col=ff><img=2>Bob", add("<img=77><col=ff>Bob", "Bob"));
		assertEquals("<col=ff><img=3>Bob", add("<col=ff><img=3>Bob", "Bob"));
	}

	@Test
	public void leavesUnrelatedTargetAlone()
	{
		assertEquals("", add("", "Bob"));
		assertEquals("Goblin", add("Goblin", "Bob"));
	}

	@Test
	public void keysMatchBetweenChatAndMenu()
	{
		assertEquals(MenuTargets.toKey("Iron Bob"), MenuTargets.toKey("<img=2>iron\u00A0Bob"));
		assertEquals(MenuTargets.toKey("Iron Bob"), MenuTargets.toKey("Iron_Bob"));
	}

	@Test
	public void readsEveryIcon()
	{
		for (AccountType type : AccountType.values())
		{
			assertEquals(type, AccountType.fromText(type.getIconTag() + "Bob"));
			assertEquals(type, AccountType.fromText("<img=77>" + type.getIconTag() + "Bob"));
		}
		assertNull(AccountType.fromText("<img=22>Bob"));
		assertNull(AccountType.fromText("Bob"));
	}
}
