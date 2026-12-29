package com.ironmanmenuicons;

import com.google.inject.Provides;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import javax.annotation.Nullable;
import javax.inject.Inject;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.MenuEntry;
import net.runelite.api.Player;
import net.runelite.api.WorldType;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.hiscore.HiscoreEndpoint;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.util.Text;

/**
 * Shows ironman icons in the right-click menu of other players. It only changes the text of existing menu entries:
 * it never adds, removes or reorders them.
 */
@Slf4j
@PluginDescriptor(
	name = "Ironman Menu Icons",
	description = "Shows the ironman icon next to player names in the right-click menu",
	tags = {"ironman", "hardcore", "ultimate", "group", "hcim", "uim", "gim", "menu", "right-click", "players"}
)
public class IronmanMenuIconsPlugin extends Plugin
{
	/**
	 * Limits the requests caused by right-clicking a stack of players.
	 */
	static final int MAX_LOOKUPS_PER_MENU = 3;

	/**
	 * One slow or failed lookup is ignored, but this many in a row suggest that the hiscores are down.
	 */
	static final int FAILURES_BEFORE_PAUSE = 3;

	private static final long PAUSE_AFTER_FAILURES = TimeUnit.SECONDS.toNanos(10);

	private static final Set<ChatMessageType> PLAYER_CHAT = EnumSet.of(
		ChatMessageType.PUBLICCHAT,
		ChatMessageType.PRIVATECHAT,
		ChatMessageType.FRIENDSCHAT,
		ChatMessageType.CLAN_CHAT,
		ChatMessageType.CLAN_GUEST_CHAT,
		ChatMessageType.CLAN_GIM_CHAT
	);

	/**
	 * Worlds where characters are separate from the main game, or that exist for PvP.
	 */
	private static final Set<WorldType> EXCLUDED_WORLDS = EnumSet.of(
		WorldType.BETA_WORLD,
		WorldType.NOSAVE_MODE,
		WorldType.QUEST_SPEEDRUNNING,
		WorldType.PVP_ARENA,
		WorldType.LAST_MAN_STANDING
	);

	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private IronmanMenuIconsConfig config;

	@Inject
	private HiscoreAccountTypeLookup hiscoreLookup;

	// Everything below except active is only used on the client thread
	private final AccountTypeCache cache = new AccountTypeCache(System::nanoTime);
	private final Set<String> pendingLookups = new HashSet<>();
	private int consecutiveFailures;
	private long lastFailure;

	private volatile boolean active;

	@Provides
	IronmanMenuIconsConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(IronmanMenuIconsConfig.class);
	}

	@Override
	protected void startUp()
	{
		active = true;
	}

	@Override
	protected void shutDown()
	{
		active = false;
		clientThread.invoke(() ->
		{
			cache.clear();
			pendingLookups.clear();
			consecutiveFailures = 0;
		});
	}

	@Subscribe
	public void onChatMessage(ChatMessage event)
	{
		String sender = event.getName();
		if (sender == null || !PLAYER_CHAT.contains(event.getType()) || !isMainGameWorld())
		{
			return;
		}

		String key = MenuTargets.toKey(sender);
		if (key.isEmpty())
		{
			return;
		}

		AccountType type = AccountType.fromText(sender);
		if (type != null)
		{
			cache.putFromChat(key, type);
		}
		else if (event.getType() == ChatMessageType.PUBLICCHAT && !AccountType.hasAnyIcon(sender))
		{
			// Ironmen always have their icon in public chat, so this player is not one
			cache.putFromChat(key, null);
		}
	}

	@Subscribe
	public void onMenuOpened(MenuOpened event)
	{
		if (!isAllowedHere())
		{
			return;
		}

		int lookups = 0;
		MenuEntry[] entries = event.getMenuEntries();
		// The last entry is at the top of the menu, so start there
		for (int i = entries.length - 1; i >= 0; i--)
		{
			MenuEntry entry = entries[i];
			String name = playerName(entry);
			if (name == null)
			{
				continue;
			}

			String key = MenuTargets.toKey(name);
			AccountTypeCache.Entry known = cache.get(key);
			if (known != null)
			{
				addIcon(entry, name, known.getType());
				continue;
			}

			if (!pendingLookups.contains(key))
			{
				if (lookups >= MAX_LOOKUPS_PER_MENU || !canLookUp())
				{
					continue;
				}
				lookups++;
				startLookup(key, Text.toJagexName(name));
			}
			entry.setTarget(MenuTargets.reserveSpace(entry.getTarget()));
		}
	}

	private void startLookup(String key, String name)
	{
		pendingLookups.add(key);
		hiscoreLookup.lookup(name).whenComplete((type, error) ->
			clientThread.invokeLater(() -> finishLookup(key, type, error)));
	}

	private void finishLookup(String key, @Nullable Optional<AccountType> type, @Nullable Throwable error)
	{
		if (!active)
		{
			return;
		}

		pendingLookups.remove(key);
		if (error != null || type == null)
		{
			log.debug("Hiscores lookup failed", error);
			cache.putFailure(key);
			consecutiveFailures++;
			lastFailure = System.nanoTime();
		}
		else
		{
			consecutiveFailures = 0;
			cache.putFromHiscores(key, type.orElse(null));
		}

		updateOpenMenu(key);
	}

	private void updateOpenMenu(String key)
	{
		if (!client.isMenuOpen() || !isAllowedHere())
		{
			return;
		}

		AccountTypeCache.Entry known = cache.get(key);
		if (known == null || known.getType() == null)
		{
			return;
		}

		for (MenuEntry entry : client.getMenu().getMenuEntries())
		{
			String name = playerName(entry);
			if (name != null && key.equals(MenuTargets.toKey(name)))
			{
				entry.setTarget(MenuTargets.releaseSpace(entry.getTarget()));
				addIcon(entry, name, known.getType());
			}
		}
	}

	private static void addIcon(MenuEntry entry, String name, @Nullable AccountType type)
	{
		if (type != null)
		{
			entry.setTarget(MenuTargets.addIcon(entry.getTarget(), name, type));
		}
	}

	@Nullable
	private static String playerName(MenuEntry entry)
	{
		Player player = entry.getPlayer();
		String name = player == null ? null : player.getName();
		return name == null || name.isEmpty() ? null : name;
	}

	private boolean canLookUp()
	{
		return config.hiscoreLookup()
			&& (consecutiveFailures < FAILURES_BEFORE_PAUSE
				|| System.nanoTime() - lastFailure >= PAUSE_AFTER_FAILURES);
	}

	/**
	 * Jagex does not allow extra information about possible PvP opponents, so nothing is shown where PvP is possible.
	 */
	private boolean isAllowedHere()
	{
		return isMainGameWorld()
			&& client.getVarbitValue(VarbitID.INSIDE_WILDERNESS) == 0
			&& client.getVarbitValue(VarbitID.PVP_AREA_CLIENT) == 0;
	}

	private boolean isMainGameWorld()
	{
		Set<WorldType> worldTypes = client.getWorldType();
		return !WorldType.isPvpWorld(worldTypes)
			&& HiscoreEndpoint.fromWorldTypes(worldTypes) == HiscoreEndpoint.NORMAL
			&& worldTypes.stream().noneMatch(EXCLUDED_WORLDS::contains);
	}
}
