package com.ironmanmenuicons;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import net.runelite.client.util.Filepath;

/**
 * Saves known ironmen to a text file in the plugin's own folder, one per line: name,type,source,time.
 * Must not be used from the client thread, because it reads and writes files.
 */
class PlayerStore
{
	private static final String FILE_NAME = "ironmen.csv";
	private static final String TEMPORARY_FILE_NAME = "ironmen.tmp";
	private static final String FROM_GAME = "GAME";
	private static final String FROM_HISCORES = "HISCORES";

	interface DirectorySupplier
	{
		Filepath get() throws IOException;
	}

	private final DirectorySupplier directory;

	PlayerStore(DirectorySupplier directory)
	{
		this.directory = directory;
	}

	Map<String, AccountTypeCache.Entry> load() throws IOException
	{
		Filepath file = directory.get().joinSegment(FILE_NAME);
		if (!file.exists())
		{
			return new HashMap<>();
		}
		try (BufferedReader reader = file.openBufferedReader())
		{
			return parse(reader);
		}
	}

	void save(Map<String, AccountTypeCache.Entry> ironmen) throws IOException
	{
		Filepath folder = directory.get();
		folder.createDirectories();
		// Write a separate file first, so a crash cannot leave a half-written list behind
		Filepath temporary = folder.joinSegment(TEMPORARY_FILE_NAME);
		temporary.write(format(ironmen));
		temporary.moveTo(folder.joinSegment(FILE_NAME), StandardCopyOption.REPLACE_EXISTING);
	}

	void delete() throws IOException
	{
		Filepath folder = directory.get();
		folder.joinSegment(FILE_NAME).deleteIfExists();
		folder.joinSegment(TEMPORARY_FILE_NAME).deleteIfExists();
	}

	static String format(Map<String, AccountTypeCache.Entry> ironmen)
	{
		StringBuilder text = new StringBuilder();
		ironmen.forEach((name, entry) -> text
			.append(name).append(',')
			.append(entry.getType()).append(',')
			.append(entry.isFromGame() ? FROM_GAME : FROM_HISCORES).append(',')
			.append(entry.getConfirmedAt()).append('\n'));
		return text.toString();
	}

	/**
	 * Reads saved ironmen, skipping any line that is damaged.
	 */
	static Map<String, AccountTypeCache.Entry> parse(BufferedReader reader) throws IOException
	{
		Map<String, AccountTypeCache.Entry> ironmen = new HashMap<>();
		for (String line; (line = reader.readLine()) != null; )
		{
			String[] parts = line.split(",");
			if (parts.length != 4 || parts[0].isEmpty())
			{
				continue;
			}
			try
			{
				ironmen.put(parts[0], new AccountTypeCache.Entry(AccountType.valueOf(parts[1]),
					FROM_GAME.equals(parts[2]), Long.parseLong(parts[3]), 0));
			}
			catch (IllegalArgumentException ignored)
			{
				// Not a known type or time
			}
		}
		return ironmen;
	}
}
