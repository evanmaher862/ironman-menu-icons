package com.ironmanmenuicons;

import com.google.inject.Provides;
import java.io.IOException;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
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
import net.runelite.api.events.PlayerChanged;
import net.runelite.api.events.PlayerSpawned;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ClientShutdown;
import net.runelite.client.events.ConfigChanged;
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
	internalName = "ironman-menu-icons",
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

	private static final long SAVE_INTERVAL_MINUTES = 5;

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

	@Inject
	private ScheduledExecutorService executor;

	private final AccountTypeCache cache = new AccountTypeCache(System::currentTimeMillis);
	private final PlayerStore store = createStore();
	private ScheduledFuture<?> saveTask;

	// Only used on the executor, which has a single thread
	private boolean loaded;

	// Only used on the client thread
	private final Set<String> pendingLookups = new HashSet<>();
	private final Set<String> targetsWithOurIcon = new HashSet<>();
	private int consecutiveFailures;
	private long lastFailure;

	private volatile boolean active;

	@Provides
	IronmanMenuIconsConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(IronmanMenuIconsConfig.class);
	}

	PlayerStore createStore()
	{
		return new PlayerStore(this::getPluginDirectory);
	}

	@Override
	protected void startUp()
	{
		active = true;
		executor.execute(this::applySaveSetting);
		saveTask = executor.scheduleWithFixedDelay(this::saveChanges, SAVE_INTERVAL_MINUTES, SAVE_INTERVAL_MINUTES,
			TimeUnit.MINUTES);
	}

	@Override
	protected void shutDown()
	{
		active = false;
		saveTask.cancel(false);
		executor.execute(() ->
		{
			saveChanges();
			loaded = false;
			cache.clear();
		});
		clientThread.invoke(() ->
		{
			pendingLookups.clear();
			targetsWithOurIcon.clear();
			consecutiveFailures = 0;
		});
	}

	@Subscribe
	public void onClientShutdown(ClientShutdown event)
	{
		event.waitFor(executor.submit(this::saveChanges));
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (IronmanMenuIconsConfig.GROUP.equals(event.getGroup())
			&& IronmanMenuIconsConfig.SAVE_PLAYERS.equals(event.getKey()))
		{
			executor.execute(this::applySaveSetting);
		}
	}

	/**
	 * Loads the saved ironmen, or deletes them if saving is turned off.
	 */
	private void applySaveSetting()
	{
		try
		{
			if (!config.savePlayers())
			{
				loaded = false;
				store.delete();
				// Nothing is on disk any more, so everything needs saving if this is turned back on
				cache.markUnsaved();
			}
			else if (!loaded)
			{
				cache.addSaved(store.load());
				loaded = true;
				saveChanges();
			}
		}
		catch (IOException e)
		{
			log.warn("Could not load or delete saved ironmen", e);
		}
	}

	private void saveChanges()
	{
		// Without a successful load, saving would overwrite names that could not be read
		if (!loaded || !config.savePlayers())
		{
			return;
		}

		Map<String, AccountTypeCache.Entry> ironmen = cache.takeUnsaved();
		if (ironmen == null)
		{
			return;
		}
		try
		{
			store.save(ironmen);
		}
		catch (IOException e)
		{
			cache.markUnsaved();
			log.warn("Could not save ironmen", e);
		}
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
			cache.putFromGame(key, type);
		}
		else if (event.getType() == ChatMessageType.PUBLICCHAT && !AccountType.hasAnyIcon(sender))
		{
			// Ironmen always have their icon in public chat, so this player is not one
			cache.putFromGame(key, null);
		}
	}

	@Subscribe
	public void onPlayerSpawned(PlayerSpawned event)
	{
		rememberArmour(event.getPlayer());
	}

	/**
	 * Posted when a player's appearance changes, such as when they put on armour.
	 */
	@Subscribe
	public void onPlayerChanged(PlayerChanged event)
	{
		rememberArmour(event.getPlayer());
	}

	/**
	 * Remembers players in view who wear ironman armour. Nothing is shown until their menu is opened.
	 */
	private void rememberArmour(Player player)
	{
		// Checked first because almost nobody wears it
		AccountType worn = IronmanArmour.getType(player);
		if (worn == null || player == client.getLocalPlayer() || !isAllowedHere())
		{
			return;
		}

		String name = player.getName();
		String key = name == null ? "" : MenuTargets.toKey(name);
		if (!key.isEmpty())
		{
			cache.confirmFromGame(key, worn);
		}
	}

	@Subscribe
	public void onMenuOpened(MenuOpened event)
	{
		targetsWithOurIcon.clear();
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
			AccountTypeCache.Entry known = findKnown(key, entry.getPlayer());
			boolean hasIcon = known != null && known.getType() != null;
			if (hasIcon)
			{
				addIcon(entry, name, known.getType());
			}
			if (known != null && !cache.needsCheck(known))
			{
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
			if (!hasIcon)
			{
				entry.setTarget(MenuTargets.reserveSpace(entry.getTarget()));
			}
		}
	}

	@Nullable
	private AccountTypeCache.Entry findKnown(String key, Player player)
	{
		AccountType worn = IronmanArmour.getType(player);
		if (worn != null)
		{
			cache.confirmFromGame(key, worn);
		}
		return cache.get(key);
	}

	private void startLookup(String key, String name)
	{
		pendingLookups.add(key);
		hiscoreLookup.lookup(name, () -> clientThread.invokeLater(() -> showEarlyIcon(key)))
			.whenComplete((type, error) -> clientThread.invokeLater(() -> finishLookup(key, type, error)));
	}

	/**
	 * Shows the standard icon while the exact type is still being looked up. This is not remembered.
	 */
	private void showEarlyIcon(String key)
	{
		if (active && pendingLookups.contains(key) && cache.get(key) == null)
		{
			updateOpenMenu(key, AccountType.IRONMAN);
		}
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
			return;
		}

		consecutiveFailures = 0;
		cache.putFromHiscores(key, type.orElse(null));
		AccountTypeCache.Entry known = cache.get(key);
		updateOpenMenu(key, known == null ? null : known.getType());
	}

	/**
	 * Adds, replaces or removes this plugin's icon for one player if the menu is still open.
	 */
	private void updateOpenMenu(String key, @Nullable AccountType type)
	{
		if (!client.isMenuOpen() || !isAllowedHere())
		{
			return;
		}

		for (MenuEntry entry : client.getMenu().getMenuEntries())
		{
			String name = playerName(entry);
			if (name == null || !key.equals(MenuTargets.toKey(name)))
			{
				continue;
			}

			String target = entry.getTarget();
			if (targetsWithOurIcon.contains(target))
			{
				target = MenuTargets.removeIcon(target);
			}
			entry.setTarget(MenuTargets.releaseSpace(target));
			if (type != null)
			{
				addIcon(entry, name, type);
			}
		}
	}

	private void addIcon(MenuEntry entry, String name, AccountType type)
	{
		String target = entry.getTarget();
		String withIcon = MenuTargets.addIcon(target, name, type);
		// Unchanged if another plugin has already added an icon
		if (!withIcon.equals(target))
		{
			entry.setTarget(withIcon);
			targetsWithOurIcon.add(withIcon);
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
