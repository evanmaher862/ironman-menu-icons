package com.ironmanmenuicons;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import javax.annotation.Nullable;
import lombok.Value;

/**
 * Remembers account types for this session only. Nothing is written to disk.
 * Must only be used from the client thread.
 */
class AccountTypeCache
{
	static final int MAX_PLAYERS = 2000;
	static final long HISCORE_LIFETIME = TimeUnit.HOURS.toNanos(1);
	static final long FAILURE_LIFETIME = TimeUnit.MINUTES.toNanos(1);

	@Value
	static class Entry
	{
		/**
		 * Null when the player is not known to be an ironman.
		 */
		@Nullable
		AccountType type;
		boolean fromChat;
		long createdAt;
		long lifetime;
	}

	private final LongSupplier nanoClock;
	private final Map<String, Entry> entries = new LinkedHashMap<String, Entry>(16, 0.75f, true)
	{
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, Entry> eldest)
		{
			return size() > MAX_PLAYERS;
		}
	};

	AccountTypeCache(LongSupplier nanoClock)
	{
		this.nanoClock = nanoClock;
	}

	@Nullable
	Entry get(String key)
	{
		Entry entry = entries.get(key);
		if (entry != null && !entry.fromChat && nanoClock.getAsLong() - entry.createdAt >= entry.lifetime)
		{
			entries.remove(key);
			return null;
		}
		return entry;
	}

	void putFromChat(String key, @Nullable AccountType type)
	{
		entries.put(key, new Entry(type, true, nanoClock.getAsLong(), 0));
	}

	void putFromHiscores(String key, @Nullable AccountType type)
	{
		putUnlessSeenInChat(key, type, HISCORE_LIFETIME);
	}

	void putFailure(String key)
	{
		putUnlessSeenInChat(key, null, FAILURE_LIFETIME);
	}

	void clear()
	{
		entries.clear();
	}

	private void putUnlessSeenInChat(String key, @Nullable AccountType type, long lifetime)
	{
		// The chat icon comes from the game itself, so it always wins over a hiscores estimate
		Entry existing = entries.get(key);
		if (existing == null || !existing.fromChat)
		{
			entries.put(key, new Entry(type, false, nanoClock.getAsLong(), lifetime));
		}
	}
}
