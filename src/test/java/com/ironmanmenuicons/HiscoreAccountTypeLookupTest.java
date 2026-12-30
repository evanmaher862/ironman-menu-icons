package com.ironmanmenuicons;

import com.google.common.collect.ImmutableMap;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import net.runelite.client.hiscore.HiscoreClient;
import net.runelite.client.hiscore.HiscoreEndpoint;
import net.runelite.client.hiscore.HiscoreResult;
import net.runelite.client.hiscore.HiscoreSkill;
import net.runelite.client.hiscore.Skill;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import org.junit.Before;
import org.junit.Test;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Slow and failed hiscores requests. A request that failed with a server error never completes.
 */
public class HiscoreAccountTypeLookupTest
{
	private static final HiscoreResult RANKED = result(100);

	private final HiscoreClient client = mock(HiscoreClient.class);
	private final List<CompletableFuture<HiscoreResult>> ironmanRequests = new CopyOnWriteArrayList<>();

	@Before
	public void before()
	{
		when(client.lookupAsync(anyString(), any())).thenReturn(CompletableFuture.completedFuture(null));
		when(client.lookupAsync(anyString(), eq(HiscoreEndpoint.NORMAL)))
			.thenReturn(CompletableFuture.completedFuture(RANKED));
		when(client.lookupAsync(anyString(), eq(HiscoreEndpoint.IRONMAN))).thenAnswer(i ->
		{
			CompletableFuture<HiscoreResult> request = new CompletableFuture<>();
			ironmanRequests.add(request);
			return request;
		});
	}

	private static HiscoreResult result(long xp)
	{
		return new HiscoreResult("Bob", ImmutableMap.of(HiscoreSkill.OVERALL, new Skill(1, 1500, xp)));
	}

	private void answer(HiscoreEndpoint endpoint, CompletableFuture<HiscoreResult> answer)
	{
		when(client.lookupAsync(anyString(), eq(endpoint))).thenReturn(answer);
	}

	/**
	 * Runs a lookup where the ironman hiscores answer right away and the given ones never do.
	 */
	private CompletableFuture<Optional<AccountType>> lookupWithout(HiscoreEndpoint... silent)
	{
		answer(HiscoreEndpoint.IRONMAN, CompletableFuture.completedFuture(RANKED));
		for (HiscoreEndpoint endpoint : silent)
		{
			answer(endpoint, new CompletableFuture<>());
		}
		return lookup(50, 300);
	}

	private CompletableFuture<Optional<AccountType>> lookup(long retryMillis, long timeoutMillis)
	{
		return new HiscoreAccountTypeLookup(client, retryMillis, timeoutMillis).lookup("Bob", () ->
		{
		});
	}

	private void waitForRequests(int count) throws InterruptedException
	{
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
		while (ironmanRequests.size() < count)
		{
			assertTrue("only " + ironmanRequests.size() + " requests", System.nanoTime() < deadline);
			Thread.sleep(2);
		}
	}

	@Test
	public void asksAgainWhenThereIsNoAnswer() throws Exception
	{
		CompletableFuture<Optional<AccountType>> lookup = lookup(50, 10_000);
		waitForRequests(2);
		ironmanRequests.get(1).complete(RANKED);
		assertEquals(Optional.of(AccountType.IRONMAN), lookup.get(5, TimeUnit.SECONDS));
	}

	@Test
	public void slowFirstAnswerIsStillUsed() throws Exception
	{
		CompletableFuture<Optional<AccountType>> lookup = lookup(50, 10_000);
		waitForRequests(2);
		ironmanRequests.get(0).complete(RANKED);
		assertEquals(Optional.of(AccountType.IRONMAN), lookup.get(5, TimeUnit.SECONDS));
	}

	@Test
	public void connectionFailureIsRetried() throws Exception
	{
		CompletableFuture<Optional<AccountType>> lookup = lookup(50, 10_000);
		ironmanRequests.get(0).completeExceptionally(new java.io.IOException("offline"));
		assertFalse(lookup.isDone());
		waitForRequests(2);
		ironmanRequests.get(1).complete(null);
		assertEquals(Optional.empty(), lookup.get(5, TimeUnit.SECONDS));
	}

	@Test
	public void quickAnswerIsNotAskedTwice() throws Exception
	{
		CompletableFuture<Optional<AccountType>> lookup = lookup(50, 10_000);
		ironmanRequests.get(0).complete(null);
		assertEquals(Optional.empty(), lookup.get(5, TimeUnit.SECONDS));
		Thread.sleep(200);
		assertEquals(1, ironmanRequests.size());
	}

	@Test
	public void finishesAsSoonAsTheTypeIsSettled() throws Exception
	{
		answer(HiscoreEndpoint.HARDCORE_IRONMAN, CompletableFuture.completedFuture(RANKED));
		assertEquals(Optional.of(AccountType.HARDCORE_IRONMAN),
			lookupWithout(HiscoreEndpoint.ULTIMATE_IRONMAN).getNow(null));

		answer(HiscoreEndpoint.ULTIMATE_IRONMAN, CompletableFuture.completedFuture(RANKED));
		assertEquals(Optional.of(AccountType.ULTIMATE_IRONMAN),
			lookupWithout(HiscoreEndpoint.HARDCORE_IRONMAN).getNow(null));

		answer(HiscoreEndpoint.NORMAL, CompletableFuture.completedFuture(result(200)));
		assertEquals("former ironman", Optional.empty(),
			lookupWithout(HiscoreEndpoint.HARDCORE_IRONMAN, HiscoreEndpoint.ULTIMATE_IRONMAN).getNow(null));

		// Three lookups, so one request each: nothing is asked a second time once it is no longer needed
		Thread.sleep(200);
		verify(client, times(3)).lookupAsync(anyString(), eq(HiscoreEndpoint.HARDCORE_IRONMAN));
	}

	@Test
	public void neverGuessesWhenAnAnswerIsMissing() throws Exception
	{
		answer(HiscoreEndpoint.HARDCORE_IRONMAN, CompletableFuture.completedFuture(RANKED));
		assertFails("could be a former ironman", lookupWithout(HiscoreEndpoint.NORMAL));

		answer(HiscoreEndpoint.NORMAL, CompletableFuture.completedFuture(RANKED));
		assertFails("could be a hardcore ironman", lookupWithout(HiscoreEndpoint.HARDCORE_IRONMAN));

		answer(HiscoreEndpoint.HARDCORE_IRONMAN, CompletableFuture.completedFuture(null));
		assertFails("could be an ultimate ironman", lookupWithout(HiscoreEndpoint.ULTIMATE_IRONMAN));
	}

	private static void assertFails(String message, CompletableFuture<Optional<AccountType>> lookup) throws Exception
	{
		assertFalse(message, lookup.isDone());
		try
		{
			lookup.get(5, TimeUnit.SECONDS);
			fail(message);
		}
		catch (ExecutionException expected)
		{
			// Timed out
		}
	}

	@Test(expected = ExecutionException.class)
	public void givesUpAfterTwoAttempts() throws Exception
	{
		try
		{
			lookup(50, 300).get(5, TimeUnit.SECONDS);
		}
		finally
		{
			assertEquals(2, ironmanRequests.size());
		}
	}
}
