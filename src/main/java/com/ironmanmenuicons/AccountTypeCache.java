package com.ironmanmenuicons;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import javax.annotation.Nullable;
import lombok.Value;

/**
 * Remembers which players are ironmen, and for a shorter time which players are not. Only ironmen are ever saved.
 * Methods are synchronized because saving and loading happen away from the client thread.
 */
class AccountTypeCache
{
	static final int MAX_IRONMEN = 10_000;
	static final int MAX_OTHERS = 2_000;

	/**
	 * An ironman is forgotten when nothing has confirmed their type for this long.
	 */
	static final long IRONMAN_LIFETIME = TimeUnit.DAYS.toMillis(90);
	/**
	 * How long before an ironman is looked up on the hiscores again.
	 */
	static final long CHECK_INTERVAL = TimeUnit.DAYS.toMillis(1);
	/**
	 * How long players who do not appear to be ironmen are remembered, by where that came from.
	 */
	static final long HISCORE_LIFETIME = TimeUnit.HOURS.toMillis(1);
	static final long GAME_LIFETIME = TimeUnit.DAYS.toMillis(1);
	static final long FAILURE_LIFETIME = TimeUnit.SECONDS.toMillis(5);

	@Value
	static class Entry
	{
		/**
		 * Null when the player is not known to be an ironman.
		 */
		@Nullable
		AccountType type;
		/**
		 * Whether the game itself showed the type, in chat or through armour, rather than the hiscores.
		 */
		boolean fromGame;
		long confirmedAt;
		/**
		 * When an ironman should be looked up again, or when any other entry stops being valid.
		 */
		long checkAgainAt;
	}

	/**
	 * Seeing the same ironman again only causes a new save after this long.
	 */
	private static final long SAVE_AGAIN_AFTER = TimeUnit.HOURS.toMillis(1);

	private final LongSupplier clock;
	private final Map<String, Entry> ironmen = limitedMap(MAX_IRONMEN);
	private final Map<String, Entry> others = limitedMap(MAX_OTHERS);
	private boolean unsavedChanges;

	/**
	 * @param clock the current time in milliseconds since the epoch
	 */
	AccountTypeCache(LongSupplier clock)
	{
		this.clock = clock;
	}

	@Nullable
	synchronized Entry get(String key)
	{
		long now = clock.getAsLong();
		Entry ironman = ironmen.get(key);
		if (ironman != null)
		{
			if (now - ironman.confirmedAt < IRONMAN_LIFETIME)
			{
				return ironman;
			}
			ironmen.remove(key);
			unsavedChanges = true;
		}

		Entry other = others.get(key);
		if (other != null && now >= other.checkAgainAt)
		{
			others.remove(key);
			return null;
		}
		return other;
	}

	/**
	 * Whether the hiscores should be asked about this entry again. Group ironmen cannot be looked up.
	 */
	synchronized boolean needsCheck(Entry entry)
	{
		return entry.type != null && !entry.type.isGroup() && clock.getAsLong() >= entry.checkAgainAt;
	}

	synchronized void putFromGame(String key, @Nullable AccountType type)
	{
		long now = clock.getAsLong();
		if (type == null)
		{
			putOther(key, new Entry(null, true, now, now + GAME_LIFETIME));
		}
		else
		{
			putIronman(key, type, true);
		}
	}

	/**
	 * Like {@link #putFromGame}, but does nothing if the game already showed the same type recently. The newest type
	 * always wins, because players can lose hardcore status or change mode.
	 */
	synchronized void confirmFromGame(String key, AccountType type)
	{
		Entry existing = get(key);
		if (existing == null || !existing.fromGame || existing.type != type
			|| clock.getAsLong() - existing.confirmedAt >= CHECK_INTERVAL)
		{
			putFromGame(key, type);
		}
	}

	synchronized void putFromHiscores(String key, @Nullable AccountType type)
	{
		long now = clock.getAsLong();
		Entry existing = get(key);
		boolean knownFromGame = existing != null && existing.fromGame;
		if (knownFromGame && !needsCheck(existing))
		{
			// The game is more reliable than a hiscores estimate
			return;
		}

		if (type != null)
		{
			putIronman(key, type, knownFromGame && existing.type == type);
		}
		else if (knownFromGame)
		{
			// Many ironmen are not ranked, so not finding one the game showed us proves nothing
			ironmen.put(key, new Entry(existing.type, true, existing.confirmedAt, now + CHECK_INTERVAL));
		}
		else
		{
			putOther(key, new Entry(null, false, now, now + HISCORE_LIFETIME));
		}
	}

	synchronized void putFailure(String key)
	{
		long retryAt = clock.getAsLong() + FAILURE_LIFETIME;
		Entry existing = get(key);
		if (existing == null)
		{
			others.put(key, new Entry(null, false, clock.getAsLong(), retryAt));
		}
		else if (existing.type != null)
		{
			ironmen.put(key, new Entry(existing.type, existing.fromGame, existing.confirmedAt,
				Math.max(existing.checkAgainAt, retryAt)));
		}
	}

	synchronized void clear()
	{
		ironmen.clear();
		others.clear();
		unsavedChanges = false;
	}

	/**
	 * Adds saved ironmen, without replacing anything learned since.
	 */
	synchronized void addSaved(Map<String, Entry> saved)
	{
		long now = clock.getAsLong();
		saved.forEach((key, entry) ->
		{
			// Guards against a computer clock that was wrong when the file was written
			long confirmedAt = Math.min(entry.confirmedAt, now);
			if (now - confirmedAt >= IRONMAN_LIFETIME)
			{
				unsavedChanges = true;
			}
			else if (get(key) == null)
			{
				ironmen.put(key, new Entry(entry.type, entry.fromGame, confirmedAt, confirmedAt + CHECK_INTERVAL));
			}
		});
	}

	/**
	 * @return all ironmen if anything has changed since the last call, otherwise null
	 */
	@Nullable
	synchronized Map<String, Entry> takeUnsaved()
	{
		if (!unsavedChanges)
		{
			return null;
		}
		unsavedChanges = false;
		return new HashMap<>(ironmen);
	}

	synchronized void markUnsaved()
	{
		unsavedChanges = true;
	}

	private void putIronman(String key, AccountType type, boolean fromGame)
	{
		long now = clock.getAsLong();
		others.remove(key);
		Entry previous = ironmen.put(key, new Entry(type, fromGame, now, now + CHECK_INTERVAL));
		// A chatty ironman should not cause a write for every message
		if (previous == null || previous.type != type || previous.fromGame != fromGame
			|| now - previous.confirmedAt >= SAVE_AGAIN_AFTER)
		{
			unsavedChanges = true;
		}
	}

	private void putOther(String key, Entry entry)
	{
		if (ironmen.remove(key) != null)
		{
			unsavedChanges = true;
		}
		others.put(key, entry);
	}

	private static Map<String, Entry> limitedMap(int maxSize)
	{
		return new LinkedHashMap<String, Entry>(16, 0.75f, true)
		{
			@Override
			protected boolean removeEldestEntry(Map.Entry<String, Entry> eldest)
			{
				return size() > maxSize;
			}
		};
	}
}
