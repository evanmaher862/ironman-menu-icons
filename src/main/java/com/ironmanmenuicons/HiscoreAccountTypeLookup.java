package com.ironmanmenuicons;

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
	private static final long TIMEOUT_MILLIS = 5_000;

	private final HiscoreClient hiscoreClient;
	private final long timeoutMillis;

	@Inject
	HiscoreAccountTypeLookup(HiscoreClient hiscoreClient)
	{
		this(hiscoreClient, TIMEOUT_MILLIS);
	}

	HiscoreAccountTypeLookup(HiscoreClient hiscoreClient, long timeoutMillis)
	{
		this.hiscoreClient = hiscoreClient;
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

		return CompletableFuture.allOf(normal, hardcore, ultimate).thenApply(done ->
		{
			if (normal.join() > ironmanXp)
			{
				return Optional.empty();
			}
			if (hardcore.join() == ironmanXp)
			{
				return Optional.of(AccountType.HARDCORE_IRONMAN);
			}
			return Optional.of(ultimate.join() == ironmanXp ? AccountType.ULTIMATE_IRONMAN : AccountType.IRONMAN);
		});
	}

	private CompletableFuture<Long> experience(String playerName, HiscoreEndpoint endpoint)
	{
		// HiscoreClient never completes its future when the hiscores answer with an error, so a timeout is required
		return hiscoreClient.lookupAsync(playerName, endpoint)
			.orTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
			.thenApply(HiscoreAccountTypeLookup::overallExperience);
	}

	private static long overallExperience(@Nullable HiscoreResult result)
	{
		Skill overall = result == null ? null : result.getSkill(HiscoreSkill.OVERALL);
		return overall == null || overall.getExperience() <= 0 ? NOT_RANKED : overall.getExperience();
	}
}
