package com.ironmanmenuicons;

import com.google.gson.Gson;
import com.google.inject.Guice;
import com.google.inject.Injector;
import com.google.inject.Provider;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.Menu;
import net.runelite.api.MenuEntry;
import net.runelite.api.Player;
import net.runelite.api.PlayerComposition;
import net.runelite.api.WorldType;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.events.PlayerChanged;
import net.runelite.api.events.PlayerSpawned;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.kit.KitType;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.ClientShutdown;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.hiscore.HiscoreClient;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.junit.After;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mockito;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Runs the plugin on RuneLite's real event bus and hiscore client. Only the game and the network are simulated.
 */
public class IronmanMenuIconsPluginTest
{
	private static final String IRON = "hiscore_oldschool_ironman";
	private static final String NORMAL = "hiscore_oldschool";
	private static final String HARDCORE = "hiscore_oldschool_hardcore_ironman";
	private static final String ULTIMATE = "hiscore_oldschool_ultimate";

	private final Client client = mock(Client.class);
	private final Queue<Runnable> clientThreadQueue = new ConcurrentLinkedQueue<>();
	private final EventBus eventBus = new EventBus(e ->
	{
		throw new AssertionError(e);
	});

	private final Map<String, Long> hiscores = new ConcurrentHashMap<>();
	private final List<String> requests = new CopyOnWriteArrayList<>();
	private volatile int errorCode;
	private volatile CountDownLatch networkGate = new CountDownLatch(0);
	private boolean lookupEnabled = true;
	private boolean saveEnabled = true;
	/**
	 * Stands in for the file. Null when it does not exist.
	 */
	private Map<String, AccountTypeCache.Entry> file;
	private int saves;
	private Injector injector;

	private class TestPlugin extends IronmanMenuIconsPlugin
	{
		@Override
		PlayerStore createStore()
		{
			return new PlayerStore(null)
			{
				@Override
				Map<String, AccountTypeCache.Entry> load()
				{
					return file == null ? new HashMap<>() : new HashMap<>(file);
				}

				@Override
				void save(Map<String, AccountTypeCache.Entry> ironmen)
				{
					file = ironmen;
					saves++;
				}

				@Override
				void delete()
				{
					file = null;
				}
			};
		}
	}

	private OkHttpClient okHttp;
	private IronmanMenuIconsPlugin plugin;

	@Before
	public void before()
	{
		okHttp = new OkHttpClient.Builder().addInterceptor(chain ->
		{
			String board = chain.request().url().pathSegments().get(0).substring(2);
			String player = chain.request().url().queryParameter("player");
			requests.add(board + ":" + player);
			try
			{
				networkGate.await(5, TimeUnit.SECONDS);
			}
			catch (InterruptedException e)
			{
				throw new java.io.IOException(e);
			}
			Long xp = hiscores.get(board + ":" + player);
			int code = errorCode != 0 ? errorCode : xp == null ? 404 : 200;
			String json = "{\"skills\":[{\"id\":0,\"name\":\"Overall\",\"rank\":5,\"level\":1500,\"xp\":" + xp
				+ "}],\"activities\":[]}";
			return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("")
				.body(ResponseBody.create(MediaType.parse("application/json"), json)).build();
		}).build();

		ClientThread clientThread = mock(ClientThread.class);
		doAnswer(i -> clientThreadQueue.add(i.getArgument(0))).when(clientThread).invokeLater(any(Runnable.class));
		doAnswer(i -> clientThreadQueue.add(i.getArgument(0))).when(clientThread).invoke(any(Runnable.class));

		ScheduledExecutorService executor = mock(ScheduledExecutorService.class);
		doAnswer(i ->
		{
			i.<Runnable>getArgument(0).run();
			return null;
		}).when(executor).execute(any(Runnable.class));
		doAnswer(i ->
		{
			i.<Runnable>getArgument(0).run();
			return CompletableFuture.completedFuture(null);
		}).when(executor).submit(any(Runnable.class));
		doAnswer(i -> mock(ScheduledFuture.class)).when(executor)
			.scheduleWithFixedDelay(any(Runnable.class), anyLong(), anyLong(), any());

		injector = Guice.createInjector(binder ->
		{
			binder.bind(Client.class).toInstance(client);
			binder.bind(ScheduledExecutorService.class).toInstance(executor);
			binder.bind(ClientThread.class).toInstance(clientThread);
			binder.bind(OkHttpClient.class).toInstance(okHttp);
			binder.bind(Gson.class).toInstance(new Gson());
			Provider<HiscoreClient> hiscoreClient = binder.getProvider(HiscoreClient.class);
			binder.bind(HiscoreAccountTypeLookup.class)
				.toProvider(() -> new HiscoreAccountTypeLookup(hiscoreClient.get(), 60_000, 500));
			binder.bind(IronmanMenuIconsConfig.class).toInstance(new IronmanMenuIconsConfig()
			{
				@Override
				public boolean hiscoreLookup()
				{
					return lookupEnabled;
				}

				@Override
				public boolean savePlayers()
				{
					return saveEnabled;
				}
			});
		});
		when(client.getWorldType()).thenReturn(EnumSet.of(WorldType.MEMBERS));
		start();
	}

	private void start()
	{
		plugin = new TestPlugin();
		injector.injectMembers(plugin);
		plugin.startUp();
		eventBus.register(plugin);
	}

	private void stop()
	{
		eventBus.unregister(plugin);
		plugin.shutDown();
	}

	private void setSaving(boolean enabled)
	{
		saveEnabled = enabled;
		ConfigChanged event = new ConfigChanged();
		event.setGroup(IronmanMenuIconsConfig.GROUP);
		event.setKey(IronmanMenuIconsConfig.SAVE_PLAYERS);
		eventBus.post(event);
	}

	@After
	public void after()
	{
		networkGate.countDown();
		okHttp.dispatcher().executorService().shutdownNow();
	}

	@Test
	public void ironmanSeenInChatNeedsNoRequest()
	{
		chat(ChatMessageType.CLAN_CHAT, "<img=41>Iron\u00A0Bob");
		assertEquals("<col=ffffff><img=41>Iron Bob<col=ff00>  (level-90)", open("Iron Bob")[0].getTarget());
		assertTrue(requests.isEmpty());
	}

	@Test
	public void normalPlayerSeenInPublicChatNeedsNoRequest()
	{
		chat(ChatMessageType.PUBLICCHAT, "Bob");
		assertEquals(target("Bob"), open("Bob")[0].getTarget());
		assertTrue(requests.isEmpty());
	}

	@Test
	public void missingIconElsewhereIsNotProof() throws Exception
	{
		rank(IRON, "Bob", 100);
		rank(NORMAL, "Bob", 100);
		chat(ChatMessageType.FRIENDSCHAT, "Bob");
		chat(ChatMessageType.PUBLICCHAT, "<img=0>Bob");
		assertEquals("<img=2>", iconAfterLookup("Bob"));
	}

	@Test
	public void eachIronmanTypeFromHiscores() throws Exception
	{
		for (String name : Arrays.asList("Iron", "Hard", "Ult", "Dead hc", "Ex iron", "Ex ult"))
		{
			rank(IRON, name, 500);
			rank(NORMAL, name, name.equals("Ex iron") ? 501 : 500);
		}
		rank(HARDCORE, "Hard", 500);
		rank(HARDCORE, "Dead hc", 300);
		rank(ULTIMATE, "Ult", 500);
		rank(ULTIMATE, "Ex ult", 300);
		rank(NORMAL, "Main", 500);

		assertEquals("<img=2>", iconAfterLookup("Iron"));
		assertEquals("<img=10>", iconAfterLookup("Hard"));
		assertEquals("<img=3>", iconAfterLookup("Ult"));
		assertEquals("<img=2>", iconAfterLookup("Dead hc"));
		assertEquals("<img=2>", iconAfterLookup("Ex ult"));
		assertEquals("", iconAfterLookup("Ex iron"));

		requests.clear();
		assertEquals("", iconAfterLookup("Main"));
		assertEquals("a normal player costs one request", 1, requests.size());
	}

	@Test
	public void openMenuUpdatesInPlaceAndResultIsReused() throws Exception
	{
		rank(IRON, "Bob", 100);
		rank(NORMAL, "Bob", 100);
		MenuEntry[] menu = open("Bob", "Bob", null);
		assertEquals(target("Bob") + MenuTargets.ICON_SPACE, menu[0].getTarget());
		settle();
		assertEquals("<col=ffffff><img=2>Bob<col=ff00>  (level-90)", menu[0].getTarget());
		assertEquals(menu[0].getTarget(), menu[1].getTarget());
		assertEquals("Walk target", menu[2].getTarget());
		int count = requests.size();
		assertEquals("<col=ffffff><img=2>Bob<col=ff00>  (level-90)", open("Bob")[0].getTarget());
		settle();
		assertEquals(count, requests.size());
	}

	@Test
	public void lateResultDoesNotTouchAnotherPlayersMenu() throws Exception
	{
		rank(IRON, "Bob", 100);
		rank(NORMAL, "Bob", 100);
		networkGate = new CountDownLatch(1);
		open("Bob");
		open("Bob");
		chat(ChatMessageType.PUBLICCHAT, "Alice");
		MenuEntry[] alice = open("Alice");
		networkGate.countDown();
		settle();
		assertEquals(target("Alice"), alice[0].getTarget());
		assertEquals("reopening must not repeat a pending lookup", 1,
			requests.stream().filter(r -> r.equals(IRON + ":Bob")).count());
	}

	@Test
	public void stackOfPlayersIsLimited() throws Exception
	{
		open("A", "B", "C", "D", "E", "F");
		settle();
		assertEquals(IronmanMenuIconsPlugin.MAX_LOOKUPS_PER_MENU, requests.size());
		assertTrue("top of the menu goes first", requests.contains(IRON + ":F"));
	}

	@Test
	public void oneFailureDoesNotBlockOtherPlayers() throws Exception
	{
		rank(IRON, "Alice", 100);
		rank(NORMAL, "Alice", 100);
		failLookup("Bob");
		assertEquals("<img=2>", iconAfterLookup("Alice"));
	}

	@Test
	public void repeatedFailuresPauseLookups() throws Exception
	{
		for (int i = 0; i < IronmanMenuIconsPlugin.FAILURES_BEFORE_PAUSE; i++)
		{
			failLookup("Bob" + i);
		}
		requests.clear();
		open("Alice");
		settle();
		assertTrue(requests.isEmpty());
	}

	@Test
	public void successResetsTheFailureCount() throws Exception
	{
		for (int i = 0; i < IronmanMenuIconsPlugin.FAILURES_BEFORE_PAUSE - 1; i++)
		{
			failLookup("Bob" + i);
		}
		iconAfterLookup("Main");
		failLookup("Carl");
		requests.clear();
		open("Alice");
		settle();
		assertEquals(1, requests.size());
	}

	@Test
	public void remainingRequestsRunTogether() throws Exception
	{
		rank(IRON, "Bob", 100);
		rank(NORMAL, "Bob", 100);
		networkGate = new CountDownLatch(1);
		MenuEntry[] menu = open("Bob");
		waitForRequests(1);
		CountDownLatch first = networkGate;
		networkGate = new CountDownLatch(1);
		first.countDown();
		// The second gate is still closed, so these can only all arrive if none waits for another
		waitForRequests(4);
		networkGate.countDown();
		settle();
		assertEquals("<img=2>", icon(menu[0]));
	}

	@Test
	public void nothingHappensInPvpOrOtherGameModes() throws Exception
	{
		chat(ChatMessageType.PUBLICCHAT, "<img=2>Bob");
		for (int varbit : new int[]{VarbitID.INSIDE_WILDERNESS, VarbitID.PVP_AREA_CLIENT})
		{
			when(client.getVarbitValue(varbit)).thenReturn(1);
			assertEquals(target("Bob"), open("Bob")[0].getTarget());
			assertEquals(target("Alice"), open("Alice")[0].getTarget());
			when(client.getVarbitValue(varbit)).thenReturn(0);
		}
		for (WorldType type : new WorldType[]{WorldType.PVP, WorldType.DEADMAN,
			WorldType.SEASONAL, WorldType.TOURNAMENT_WORLD, WorldType.BETA_WORLD, WorldType.LAST_MAN_STANDING})
		{
			when(client.getWorldType()).thenReturn(EnumSet.of(type));
			assertEquals(type.name(), target("Bob"), open("Bob")[0].getTarget());
			assertEquals(type.name(), target("Alice"), open("Alice")[0].getTarget());
		}
		settle();
		assertTrue(requests.isEmpty());
	}

	@Test
	public void enteringWildernessDuringLookupHidesResult() throws Exception
	{
		rank(IRON, "Bob", 100);
		rank(NORMAL, "Bob", 100);
		MenuEntry[] menu = open("Bob");
		when(client.getVarbitValue(VarbitID.INSIDE_WILDERNESS)).thenReturn(1);
		settle();
		assertEquals("", icon(menu[0]));
	}

	@Test
	public void settingTurnsRequestsOff() throws Exception
	{
		lookupEnabled = false;
		assertEquals(target("Bob"), open("Bob")[0].getTarget());
		settle();
		assertTrue(requests.isEmpty());
	}

	@Test
	public void shutdownDropsLateResultsAndMemory() throws Exception
	{
		setSaving(false);
		rank(IRON, "Bob", 100);
		rank(NORMAL, "Bob", 100);
		chat(ChatMessageType.PUBLICCHAT, "<img=2>Alice");
		MenuEntry[] menu = open("Bob");
		eventBus.unregister(plugin);
		plugin.shutDown();
		settle();
		assertEquals("", icon(menu[0]));
		lookupEnabled = false;
		plugin.startUp();
		eventBus.register(plugin);
		assertEquals(target("Alice"), open("Alice")[0].getTarget());
	}

	@Test
	public void entriesAreNeverAddedRemovedOrReordered() throws Exception
	{
		rank(IRON, "Bob", 100);
		rank(NORMAL, "Bob", 100);
		MenuEntry[] menu = open("Bob", null, "Alice");
		MenuEntry[] before = menu.clone();
		settle();
		assertTrue(Arrays.equals(before, menu));
		Mockito.verify(client.getMenu(), Mockito.never()).setMenuEntries(any());
		Mockito.verify(client.getMenu(), Mockito.never()).createMenuEntry(Mockito.anyInt());
		for (MenuEntry entry : menu)
		{
			Mockito.verify(entry, Mockito.never()).setOption(anyString());
			Mockito.verify(entry, Mockito.never()).setType(any());
			Mockito.verify(entry, Mockito.never()).setDeprioritized(Mockito.anyBoolean());
		}
	}

	@Test
	public void earlyIconIsThenCorrected() throws Exception
	{
		rank(IRON, "Hard", 100);
		rank(NORMAL, "Hard", 100);
		rank(HARDCORE, "Hard", 100);
		rank(IRON, "Ex iron", 100);
		rank(NORMAL, "Ex iron", 200);
		assertEquals("<img=2>", earlyIcon("Hard"));
		assertEquals("<img=10>", icon(client.getMenu().getMenuEntries()[0]));
		assertEquals("<img=2>", earlyIcon("Ex iron"));
		assertEquals(target("Ex iron"), client.getMenu().getMenuEntries()[0].getTarget());
		assertEquals("", iconAfterLookup("Ex iron"));
	}

	/**
	 * Holds back the later requests, and returns the icon shown in the meantime.
	 */
	private String earlyIcon(String name) throws InterruptedException
	{
		requests.clear();
		networkGate = new CountDownLatch(1);
		MenuEntry[] menu = open(name);
		waitForRequests(1);
		CountDownLatch first = networkGate;
		networkGate = new CountDownLatch(1);
		first.countDown();
		waitForRequests(4);
		clientThreadQueue.remove().run();
		String early = icon(menu[0]);
		networkGate.countDown();
		settle();
		return early;
	}

	@Test
	public void armourNeedsNoRequest() throws Exception
	{
		Object[][] cases = {
			{KitType.HEAD, ItemID.GROUP_IRONMAN_HELM, "<img=41>"},
			{KitType.TORSO, ItemID.HARDCORE_GROUP_IRONMAN_PLATEBODY05, "<img=42>"},
			{KitType.HANDS, ItemID.GROUP_IRONMAN_GLOVES_UNRANKED, "<img=43>"},
			{KitType.LEGS, ItemID.ULTIMATE_IRONMAN_PLATELEGS, "<img=3>"},
			{KitType.HEAD, ItemID.HARDCORE_IRONMAN_HELM, "<img=10>"},
			{KitType.TORSO, ItemID.IRONMAN_PLATEBODY, "<img=2>"},
		};
		for (int i = 0; i < cases.length; i++)
		{
			MenuEntry worn = entry("P" + i);
			wear(worn, (KitType) cases[i][0], (int) cases[i][1]);
			assertEquals(cases[i][2], icon(open(worn)[0]));
			assertEquals("remembered without the armour", cases[i][2], icon(open("P" + i)[0]));
		}
		settle();
		assertTrue(requests.isEmpty());
	}

	@Test
	public void armourIsNoticedWithoutARightClick() throws Exception
	{
		eventBus.post(new PlayerSpawned(player("Gim", ItemID.GROUP_IRONMAN_HELM)));
		eventBus.post(new PlayerChanged(player("Hard gim", ItemID.HARDCORE_GROUP_IRONMAN_HELM)));
		eventBus.post(new PlayerChanged(player("Main", ItemID.RUNE_FULL_HELM)));
		assertEquals("<img=41>", icon(open("Gim")[0]));
		assertEquals("<img=42>", icon(open("Hard gim")[0]));
		settle();
		assertTrue(requests.isEmpty());
		stop();
		assertEquals(new java.util.HashSet<>(Arrays.asList("gim", "hard gim")), file.keySet());
	}

	@Test
	public void armourIsNotNoticedInPvpOrOnYourself()
	{
		lookupEnabled = false;
		Player self = player("Self", ItemID.IRONMAN_HELM);
		when(client.getLocalPlayer()).thenReturn(self);
		eventBus.post(new PlayerChanged(self));
		when(client.getVarbitValue(VarbitID.INSIDE_WILDERNESS)).thenReturn(1);
		eventBus.post(new PlayerSpawned(player("Wildy", ItemID.IRONMAN_HELM)));
		when(client.getVarbitValue(VarbitID.INSIDE_WILDERNESS)).thenReturn(0);
		when(client.getWorldType()).thenReturn(EnumSet.of(WorldType.SEASONAL));
		eventBus.post(new PlayerSpawned(player("League", ItemID.IRONMAN_HELM)));
		stop();
		assertTrue(file == null || file.isEmpty());
	}

	@Test
	public void incompletePlayersAreIgnored()
	{
		eventBus.post(new PlayerSpawned(mock(Player.class)));
		eventBus.post(new PlayerSpawned(player(null, ItemID.IRONMAN_HELM)));
		stop();
		assertTrue(file == null || file.isEmpty());
	}

	@Test
	public void savedTypeIsReplacedByNewerArmour()
	{
		chat(ChatMessageType.PUBLICCHAT, "<img=42>Gim");
		chat(ChatMessageType.PUBLICCHAT, "<img=42>Other");
		stop();
		start();
		eventBus.post(new PlayerChanged(player("Gim", ItemID.GROUP_IRONMAN_HELM)));
		assertEquals("<img=41>", icon(open("Gim")[0]));
		MenuEntry other = entry("Other");
		wear(other, KitType.HEAD, ItemID.GROUP_IRONMAN_HELM);
		assertEquals("<img=41>", icon(open(other)[0]));
	}

	@Test
	public void startingDoesNotRewriteAnUnchangedFile()
	{
		chat(ChatMessageType.PUBLICCHAT, "<img=41>Gim");
		stop();
		int before = saves;
		start();
		stop();
		assertEquals(before, saves);
	}

	private static Player player(String name, int helmet)
	{
		PlayerComposition composition = mock(PlayerComposition.class);
		when(composition.getEquipmentId(any())).thenReturn(-1);
		when(composition.getEquipmentId(KitType.HEAD)).thenReturn(helmet);
		Player player = mock(Player.class);
		when(player.getName()).thenReturn(name);
		when(player.getPlayerComposition()).thenReturn(composition);
		return player;
	}

	@Test
	public void ordinaryArmourIsIgnored() throws Exception
	{
		MenuEntry entry = entry("Bob");
		wear(entry, KitType.HEAD, ItemID.RUNE_FULL_HELM);
		open(entry);
		settle();
		assertEquals("", icon(entry));
		assertEquals(1, requests.size());
	}

	@Test
	public void ironmenAreRememberedAfterARestart() throws Exception
	{
		chat(ChatMessageType.PUBLICCHAT, "<img=41>Gim");
		chat(ChatMessageType.PUBLICCHAT, "Main");
		stop();
		assertEquals(java.util.Collections.singleton("gim"), file.keySet());
		start();
		assertEquals("<img=41>", icon(open("Gim")[0]));
		settle();
		assertTrue(requests.isEmpty());
	}

	@Test
	public void closingTheClientSaves()
	{
		chat(ChatMessageType.PUBLICCHAT, "<img=41>Gim");
		assertTrue(file == null || file.isEmpty());
		ClientShutdown event = new ClientShutdown();
		eventBus.post(event);
		assertEquals(1, event.getTasks().size());
		assertTrue(file.containsKey("gim"));
	}

	@Test
	public void turningSavingOffDeletesAndStopsSaving()
	{
		chat(ChatMessageType.PUBLICCHAT, "<img=41>Gim");
		eventBus.post(new ClientShutdown());
		assertFalse(file.isEmpty());
		setSaving(false);
		assertNull(file);
		setSaving(true);
		assertEquals("saved again", java.util.Collections.singleton("gim"), file.keySet());
		setSaving(false);
		assertNull(file);
		chat(ChatMessageType.PUBLICCHAT, "<img=2>Bob");
		eventBus.post(new ClientShutdown());
		assertNull(file);
		assertEquals("still known until the client closes", "<img=41>", icon(open("Gim")[0]));
		stop();
		assertNull(file);

		start();
		assertNull(file);
		chat(ChatMessageType.PUBLICCHAT, "<img=2>Amy");
		setSaving(true);
		assertEquals(java.util.Collections.singleton("amy"), file.keySet());
	}

	@Test
	public void startingWithSavingOffDeletesOldNames()
	{
		chat(ChatMessageType.PUBLICCHAT, "<img=41>Gim");
		stop();
		assertFalse(file.isEmpty());
		saveEnabled = false;
		start();
		assertNull(file);
	}

	@Test
	public void oldSavedIronmanIsShownWhileCheckedAgain() throws Exception
	{
		stop();
		long lastWeek = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(7);
		file = new HashMap<>();
		file.put("bob", new AccountTypeCache.Entry(AccountType.IRONMAN, false, lastWeek, 0));
		file.put("gim", new AccountTypeCache.Entry(AccountType.GROUP_IRONMAN, true, lastWeek, 0));
		start();
		rank(IRON, "Bob", 100);
		rank(NORMAL, "Bob", 200);
		MenuEntry[] menu = open("Bob");
		assertEquals("<img=2>", icon(menu[0]));
		settle();
		assertEquals("no longer an ironman", target("Bob"), menu[0].getTarget());
		requests.clear();
		assertEquals("<img=41>", icon(open("Gim")[0]));
		settle();
		assertTrue(requests.isEmpty());
	}

	@Test
	public void anotherPluginsIconIsLeftAlone() throws Exception
	{
		rank(IRON, "Bob", 100);
		rank(NORMAL, "Bob", 200);
		MenuEntry entry = entry("Bob");
		String other = "<col=ffffff><img=41>Bob";
		entry.setTarget(other);
		open(entry);
		settle();
		assertEquals(other, entry.getTarget());
	}

	private static void wear(MenuEntry entry, KitType slot, int item)
	{
		PlayerComposition composition = mock(PlayerComposition.class);
		when(composition.getEquipmentId(any())).thenReturn(-1);
		when(composition.getEquipmentId(slot)).thenReturn(item);
		Player player = entry.getPlayer();
		when(player.getPlayerComposition()).thenReturn(composition);
	}

	private void waitForRequests(int count) throws InterruptedException
	{
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
		while (requests.size() < count)
		{
			assertTrue("only sent " + requests, System.nanoTime() < deadline);
			Thread.sleep(2);
		}
	}

	private void failLookup(String name) throws InterruptedException
	{
		errorCode = 503;
		MenuEntry[] menu = open(name);
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
		while (clientThreadQueue.isEmpty())
		{
			assertTrue("failure was never reported", System.nanoTime() < deadline);
			Thread.sleep(5);
		}
		settle();
		errorCode = 0;
		assertEquals("", icon(menu[0]));
	}

	private void rank(String board, String name, long xp)
	{
		hiscores.put(board + ":" + name, xp);
	}

	private void chat(ChatMessageType type, String sender)
	{
		ChatMessage message = new ChatMessage();
		message.setType(type);
		message.setName(sender);
		message.setMessage("hi");
		eventBus.post(message);
	}

	private static String target(String name)
	{
		return "<col=ffffff>" + name + "<col=ff00>  (level-90)";
	}

	/**
	 * Opens a menu with an entry for each name. A null name makes an entry that is not about a player.
	 */
	private MenuEntry[] open(String... names)
	{
		MenuEntry[] entries = new MenuEntry[names.length];
		for (int i = 0; i < names.length; i++)
		{
			entries[i] = entry(names[i]);
		}
		return open(entries);
	}

	private MenuEntry[] open(MenuEntry... entries)
	{
		Menu menu = mock(Menu.class);
		when(menu.getMenuEntries()).thenReturn(entries);
		when(client.getMenu()).thenReturn(menu);
		when(client.isMenuOpen()).thenReturn(true);
		MenuOpened event = new MenuOpened();
		event.setMenuEntries(entries);
		eventBus.post(event);
		return entries;
	}

	private static MenuEntry entry(String name)
	{
		MenuEntry entry = mock(MenuEntry.class);
		String[] text = {name == null ? "Walk target" : target(name)};
		when(entry.getTarget()).thenAnswer(i -> text[0]);
		when(entry.setTarget(anyString())).thenAnswer(i ->
		{
			text[0] = i.getArgument(0);
			return entry;
		});
		if (name != null)
		{
			Player player = mock(Player.class);
			when(player.getName()).thenReturn(name);
			when(entry.getPlayer()).thenReturn(player);
		}
		return entry;
	}

	private String iconAfterLookup(String name) throws InterruptedException
	{
		MenuEntry[] menu = open(name);
		settle();
		return icon(menu[0]);
	}

	private static String icon(MenuEntry entry)
	{
		AccountType type = AccountType.fromText(entry.getTarget());
		return type == null ? "" : type.getIconTag();
	}

	/**
	 * Waits for the network to go quiet, then runs what was sent to the client thread.
	 */
	private void settle() throws InterruptedException
	{
		int quiet = 0;
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
		while (quiet < 5)
		{
			assertTrue("network did not settle", System.nanoTime() < deadline);
			quiet = okHttp.dispatcher().runningCallsCount() == 0 ? quiet + 1 : 0;
			Thread.sleep(5);
		}
		Queue<Runnable> tasks = new ArrayDeque<>();
		for (Runnable r; (r = clientThreadQueue.poll()) != null; )
		{
			tasks.add(r);
		}
		tasks.forEach(Runnable::run);
	}
}
