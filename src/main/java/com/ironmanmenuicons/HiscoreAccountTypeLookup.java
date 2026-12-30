package com.ironmanmenuicons;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javax.annotation.Nullable;
import javax.inject.Inject;
import net.runelite.client.hiscore.HiscoreClient;
import net.runelite.client.hiscore.HiscoreEndpoint;
import net.runelite.client.hiscore.HiscoreResult;
import net.runelite.client.hiscore.HiscoreSkill;
import net.runelite.client.hiscore.Skill;

/**
 * Works out an account type from the official hiscores.
 * <p>
 * Players stay on the ironman hiscores after giving up their status, but their experience there stops updating.
 * They are therefore only treated as an ironman while that experience still matches the normal hiscores. The same
 * comparison separates current hardcore and ultimate ironmen from those who have lost that status.
 */
class HiscoreAccountTypeLookup
{
	private static final long NOT_RANKED = -1;
	/**
	 * How long to wait for an answer before asking once more. The first answer is still used if it arrives.
	 */
	private static final long RETRY_MILLIS = 3_000;
	private static final long TIMEOUT_MILLIS = 12_000;

	private final HiscoreClient hiscoreClient;
	private final long retryMillis;
	private final long timeoutMillis;

	@Inject
	HiscoreAccountTypeLookup(HiscoreClient hiscoreClient)
	{
		this(hiscoreClient, RETRY_MILLIS, TIMEOUT_MILLIS);
	}

	HiscoreAccountTypeLookup(HiscoreClient hiscoreClient, long retryMillis, long timeoutMillis)
	{
		this.hiscoreClient = hiscoreClient;
		this.retryMillis = retryMillis;
		this.timeoutMillis = timeoutMillis;
	}

	/**
	 * @param onIronmanFound called as soon as the player is found on the ironman hiscores, before it is known whether
	 * they still are an ironman and of which kind
	 * @return the account type, or empty if the player does not appear to be an ironman
	 */
	CompletableFuture<Optional<AccountType>> lookup(String playerName, Runnable onIronmanFound)
	{
		// Most players are not ironmen, so this first request is usually the only one
		return experience(playerName, HiscoreEndpoint.IRONMAN).thenCompose(ironmanXp ->
		{
			if (ironmanXp == NOT_RANKED)
			{
				return CompletableFuture.completedFuture(Optional.empty());
			}
			onIronmanFound.run();
			return lookupVariant(playerName, ironmanXp);
		});
	}

	private CompletableFuture<Optional<AccountType>> lookupVariant(String playerName, long ironmanXp)
	{
		// Start all three before waiting for any of them
		CompletableFuture<Long> normal = experience(playerName, HiscoreEndpoint.NORMAL);
		CompletableFuture<Long> hardcore = experience(playerName, HiscoreEndpoint.HARDCORE_IRONMAN);
		CompletableFuture<Long> ultimate = experience(playerName, HiscoreEndpoint.ULTIMATE_IRONMAN);

		CompletableFuture<Optional<AccountType>> type = new CompletableFuture<>();
		List<CompletableFuture<Long>> answers = Arrays.asList(normal, hardcore, ultimate);
		for (CompletableFuture<Long> answer : answers)
		{
			answer.whenComplete((xp, error) ->
			{
				if (error != null)
				{
					type.completeExceptionally(error);
					return;
				}

				// Finish as soon as the answers so far settle it, so one slow answer does not hold up the others
				Optional<AccountType> decided = decide(ironmanXp, valueOf(normal), valueOf(hardcore), valueOf(ultimate));
				if (decided != null)
				{
					type.complete(decided);
				}
			});
		}

		// Stops the second attempt for answers that are no longer needed
		type.whenComplete((result, error) -> answers.forEach(answer -> answer.cancel(false)));
		return type;
	}

	/**
	 * Each experience value is null while it is not known yet.
	 *
	 * @return null if the known values do not settle the account type
	 */
	@Nullable
	private static Optional<AccountType> decide(long ironmanXp, @Nullable Long normalXp, @Nullable Long hardcoreXp,
		@Nullable Long ultimateXp)
	{
		if (normalXp == null)
		{
			return null;
		}
		if (normalXp > ironmanXp)
		{
			return Optional.empty();
		}
		if (hardcoreXp != null && hardcoreXp == ironmanXp)
		{
			return Optional.of(AccountType.HARDCORE_IRONMAN);
		}
		if (ultimateXp != null && ultimateXp == ironmanXp)
		{
			return Optional.of(AccountType.ULTIMATE_IRONMAN);
		}
		return hardcoreXp != null && ultimateXp != null ? Optional.of(AccountType.IRONMAN) : null;
	}

	@Nullable
	private static Long valueOf(CompletableFuture<Long> answer)
	{
		return answer.isDone() && !answer.isCompletedExceptionally() ? answer.join() : null;
	}

	private CompletableFuture<Long> experience(String playerName, HiscoreEndpoint endpoint)
	{
		// HiscoreClient never completes its future when the hiscores answer with an error, so a failed request looks
		// the same as a slow one. Ask a second time, and use whichever answer comes first.
		CompletableFuture<Long> answer = new CompletableFuture<>();
		request(playerName, endpoint, answer);
		CompletableFuture.delayedExecutor(retryMillis, TimeUnit.MILLISECONDS).execute(() ->
		{
			if (!answer.isDone())
			{
				request(playerName, endpoint, answer);
			}
		});
		return answer.orTimeout(timeoutMillis, TimeUnit.MILLISECONDS);
	}

	private void request(String playerName, HiscoreEndpoint endpoint, CompletableFuture<Long> answer)
	{
		hiscoreClient.lookupAsync(playerName, endpoint).thenAccept(result ->
			answer.complete(overallExperience(result)));
	}

	private static long overallExperience(@Nullable HiscoreResult result)
	{
		Skill overall = result == null ? null : result.getSkill(HiscoreSkill.OVERALL);
		return overall == null || overall.getExperience() <= 0 ? NOT_RANKED : overall.getExperience();
	}
}
