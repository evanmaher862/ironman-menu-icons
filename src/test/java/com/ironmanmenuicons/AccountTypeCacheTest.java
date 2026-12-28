package com.ironmanmenuicons;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import org.junit.Test;

public class AccountTypeCacheTest
{
	private long now;
	private final AccountTypeCache cache = new AccountTypeCache(() -> now);

	@Test
	public void hiscoresExpireButChatDoesNot()
	{
		cache.putFromHiscores("a", AccountType.IRONMAN);
		cache.putFromChat("b", AccountType.IRONMAN);
		cache.putFailure("c");
		now = AccountTypeCache.FAILURE_LIFETIME;
		assertNotNull(cache.get("a"));
		assertNull(cache.get("c"));
		now = AccountTypeCache.HISCORE_LIFETIME;
		assertNull(cache.get("a"));
		assertNotNull(cache.get("b"));
	}

	@Test
	public void chatWinsOverHiscores()
	{
		cache.putFromChat("a", AccountType.GROUP_IRONMAN);
		cache.putFromHiscores("a", null);
		cache.putFailure("a");
		assertEquals(AccountType.GROUP_IRONMAN, cache.get("a").getType());
		cache.putFromHiscores("b", AccountType.IRONMAN);
		cache.putFromChat("b", null);
		assertNull(cache.get("b").getType());
	}

	@Test
	public void sizeIsLimited()
	{
		for (int i = 0; i <= AccountTypeCache.MAX_PLAYERS; i++)
		{
			cache.putFromChat("p" + i, null);
		}
		assertNull(cache.get("p0"));
		assertNotNull(cache.get("p1"));
	}
}
