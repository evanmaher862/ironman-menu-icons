package com.ironmanmenuicons;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.util.Map;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class AccountTypeCacheTest
{
	private long now = 1_800_000_000_000L;
	private final AccountTypeCache cache = new AccountTypeCache(() -> now);

	private AccountType type(String key)
	{
		return cache.get(key).getType();
	}

	private static AccountTypeCache reload(AccountTypeCache from, java.util.function.LongSupplier clock) throws IOException
	{
		from.markUnsaved();
		String text = PlayerStore.format(from.takeUnsaved());
		AccountTypeCache to = new AccountTypeCache(clock);
		to.addSaved(PlayerStore.parse(new BufferedReader(new StringReader(text))));
		return to;
	}

	@Test
	public void othersExpire()
	{
		cache.putFromHiscores("hiscores", null);
		cache.putFromGame("chat", null);
		cache.putFailure("failure");
		now += AccountTypeCache.FAILURE_LIFETIME;
		assertNull(cache.get("failure"));
		assertNotNull(cache.get("hiscores"));
		now += AccountTypeCache.HISCORE_LIFETIME;
		assertNull(cache.get("hiscores"));
		assertNotNull(cache.get("chat"));
	}

	@Test
	public void ironmenStayButAreCheckedAgain()
	{
		cache.putFromHiscores("a", AccountType.IRONMAN);
		cache.putFromGame("group", AccountType.GROUP_IRONMAN);
		assertFalse(cache.needsCheck(cache.get("a")));
		now += AccountTypeCache.CHECK_INTERVAL - 1;
		assertFalse("once a day is enough", cache.needsCheck(cache.get("a")));
		now++;
		assertTrue(cache.needsCheck(cache.get("a")));
		cache.putFailure("a");
		assertFalse("a failure waits before trying again", cache.needsCheck(cache.get("a")));
		assertEquals(AccountType.IRONMAN, type("a"));
		now += AccountTypeCache.GAME_LIFETIME;
		assertFalse("group ironmen cannot be looked up", cache.needsCheck(cache.get("group")));
		cache.putFromHiscores("a", null);
		assertNull(type("a"));
		now += AccountTypeCache.IRONMAN_LIFETIME;
		assertNull(cache.get("group"));
	}

	@Test
	public void gameWinsOverHiscores()
	{
		cache.putFromGame("a", AccountType.HARDCORE_IRONMAN);
		cache.putFromHiscores("a", AccountType.IRONMAN);
		cache.putFromGame("g", AccountType.GROUP_IRONMAN);
		cache.putFromHiscores("g", null);
		assertEquals(AccountType.HARDCORE_IRONMAN, type("a"));
		assertEquals(AccountType.GROUP_IRONMAN, type("g"));

		now += AccountTypeCache.GAME_LIFETIME;
		cache.putFromHiscores("a", null);
		assertEquals("not ranked is not proof", AccountType.HARDCORE_IRONMAN, type("a"));
		assertFalse(cache.needsCheck(cache.get("a")));
		now += AccountTypeCache.GAME_LIFETIME;
		cache.putFromHiscores("a", AccountType.IRONMAN);
		assertEquals("lost hardcore status", AccountType.IRONMAN, type("a"));
		cache.putFromGame("a", null);
		assertNull("gave up ironman status", type("a"));
	}

	@Test
	public void newestTypeFromTheGameWins()
	{
		cache.putFromGame("a", AccountType.HARDCORE_GROUP_IRONMAN);
		cache.confirmFromGame("a", AccountType.GROUP_IRONMAN);
		assertEquals(AccountType.GROUP_IRONMAN, type("a"));
	}

	@Test
	public void beingSeenAgainKeepsAGroupIronmanRemembered()
	{
		cache.putFromGame("a", AccountType.GROUP_IRONMAN);
		now += AccountTypeCache.IRONMAN_LIFETIME - 1;
		cache.confirmFromGame("a", AccountType.GROUP_IRONMAN);
		now += AccountTypeCache.IRONMAN_LIFETIME - 1;
		assertNotNull(cache.get("a"));
	}

	@Test
	public void savesOnlyIronmenAndOnlyWhenChanged()
	{
		assertNull(cache.takeUnsaved());
		cache.putFromHiscores("main", null);
		cache.putFromGame("other main", null);
		cache.putFailure("failure");
		assertNull(cache.takeUnsaved());
		cache.putFromGame("iron", AccountType.IRONMAN);
		assertEquals(java.util.Collections.singleton("iron"), cache.takeUnsaved().keySet());
		cache.putFromGame("iron", AccountType.IRONMAN);
		assertNull(cache.takeUnsaved());
		cache.putFromGame("iron", null);
		assertTrue(cache.takeUnsaved().isEmpty());
	}

	@Test
	public void survivesARestart() throws IOException
	{
		cache.putFromGame("iron bob", AccountType.HARDCORE_GROUP_IRONMAN);
		cache.putFromHiscores("ult", AccountType.ULTIMATE_IRONMAN);
		now += AccountTypeCache.CHECK_INTERVAL;
		AccountTypeCache next = reload(cache, () -> now);
		assertEquals(AccountType.HARDCORE_GROUP_IRONMAN, next.get("iron bob").getType());
		assertTrue(next.get("iron bob").isFromGame());
		assertTrue(next.needsCheck(next.get("ult")));
		now += AccountTypeCache.IRONMAN_LIFETIME;
		next = reload(cache, () -> now);
		assertNull(next.get("ult"));
		assertNotNull("expired names are removed from the file", next.takeUnsaved());
	}

	@Test
	public void savedDataNeverReplacesNewerData() throws IOException
	{
		cache.putFromGame("a", AccountType.IRONMAN);
		cache.markUnsaved();
		Map<String, AccountTypeCache.Entry> saved = cache.takeUnsaved();
		cache.putFromGame("a", null);
		cache.addSaved(saved);
		assertNull(type("a"));
	}

	@Test
	public void damagedLinesAreSkipped() throws IOException
	{
		String text = "\n,,,\nbob\nbob,WIZARD,GAME,1\nbob,IRONMAN,GAME,soon\namy,IRONMAN,GAME,5\n";
		assertEquals(java.util.Collections.singleton("amy"),
			PlayerStore.parse(new BufferedReader(new StringReader(text))).keySet());
	}

	@Test
	public void crowdsOfOthersDoNotPushOutIronmen()
	{
		cache.putFromGame("iron", AccountType.GROUP_IRONMAN);
		for (int i = 0; i <= AccountTypeCache.MAX_OTHERS; i++)
		{
			cache.putFromGame("p" + i, null);
		}
		assertNull(cache.get("p0"));
		assertNotNull(cache.get("p1"));
		assertNotNull(cache.get("iron"));
	}
}
