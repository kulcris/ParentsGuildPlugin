package com.parentsguild.parentsguild;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.inject.Provides;
import java.awt.AWTEvent;
import java.awt.Color;
import java.awt.Component;
import java.awt.EventQueue;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.StandardCopyOption;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.BiConsumer;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import javax.inject.Inject;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import lombok.Value;
import lombok.With;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.ItemComposition;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.WorldType;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.StatChanged;
import net.runelite.api.events.WidgetClosed;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.clan.ClanChannel;
import net.runelite.api.WorldEntity;
import net.runelite.api.WorldView;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.client.Notifier;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.widgets.Widget;
import net.runelite.client.events.ServerNpcLoot;
import net.runelite.client.game.ChatIconManager;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.ItemStack;
import net.runelite.client.game.LootManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.DrawManager;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.ImageUtil;
import net.runelite.client.util.AsyncBufferedImage;
import net.runelite.client.util.Filepath;
import net.runelite.client.util.LinkBrowser;
import net.runelite.client.util.Text;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.FormBody;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

@Slf4j
@PluginDescriptor(
    name = "ParentsGuild",
    internalName = "parentsguild",
    description = "ParentsGuild companion for bingo drops and WOM event tracking.",
    tags = {"parentsguild", "bingo", "drops", "wom", "events", "leaderboard"}
)
public class ParentsGuildPlugin extends Plugin
{
    private static final MediaType PNG = MediaType.parse("image/png");
    private static final MediaType JSON = MediaType.parse("application/json");
    private static final String WISE_OLD_MAN_PLAYER_API = "https://api.wiseoldman.net/v2/players/";
    private static final DateTimeFormatter CAPTURED_AT_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'")
        .withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter SERVER_UTC_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        .withZone(ZoneOffset.UTC);
    private static final long RECENT_EVENT_TTL_MILLIS = 30_000L;
    private static final long CONFIG_WARNING_COOLDOWN_MILLIS = 60_000L;
    private static final long DROP_TILE_ELIGIBILITY_CACHE_MILLIS = 10_000L;
    private static final long COMPLETED_DROP_DENY_CACHE_MILLIS = TimeUnit.MINUTES.toMillis(10);
    private static final long WOM_HTTP_TIMEOUT_WARNING_MILLIS = 20_000L;
    private static final long NPC_INVENTORY_REWARD_WINDOW_MILLIS = TimeUnit.SECONDS.toMillis(12);
    private static final long BANK_WITHDRAWAL_WINDOW_MILLIS = TimeUnit.SECONDS.toMillis(5);
    private static final long RECOVERY_INTERACTION_WINDOW_MILLIS = TimeUnit.SECONDS.toMillis(12);
    private static final long LOCATION_SETTINGS_REFRESH_MILLIS = TimeUnit.MINUTES.toMillis(5);
    private static final long LOCATION_HEARTBEAT_MIN_GAP_MILLIS = TimeUnit.SECONDS.toMillis(30);
    private static final int LOCATION_HEARTBEAT_INTERVAL_SECONDS = 180;
    private static final int BINGO_STATUS_REFRESH_SECONDS = 60;
    private static final int CLAN_CHAT_RELAY_POLL_SECONDS = 10;
    private static final int PLUGIN_SYNC_PROTOCOL_VERSION = 2;
    private static final int PLUGIN_SYNC_ACTIVE_SECONDS = 60;
    private static final int PLUGIN_SYNC_PANEL_SECONDS = 300;
    private static final int PLUGIN_SYNC_IDLE_SECONDS = 900;
    private static final long PLUGIN_SYNC_RETRY_MAX_MILLIS = TimeUnit.MINUTES.toMillis(5);
    private static final long LIFETIME_LOOT_BATCH_MILLIS = TimeUnit.MINUTES.toMillis(5);
    private static final int LIFETIME_LOOT_BATCH_MAX_ENTRIES = 500;
    private static final long LIFETIME_LOOT_RETRY_MILLIS = TimeUnit.MINUTES.toMillis(1);
    private static final long BOARD_IMAGE_REFRESH_DEBOUNCE_MILLIS = 100L;
    private static final String XP_BATCHES_CONFIG_KEY = "pendingXpMetricBatchesV2";
    private static final String LIFETIME_LOOT_CONFIG_KEY = "pendingLifetimeLootV1";
    private static final long PLUGIN_IMAGE_CACHE_MAX_BYTES = 50L * 1024L * 1024L;
    private static final Map<Integer, String> BINGO_REWARD_CONTAINER_NAMES = Map.of(
        InventoryID.TRAWLER_REWARDINV, "Reward chest: Fishing trawler reward",
        InventoryID.TRAIL_REWARDINV, "Reward chest: Barrows reward",
        InventoryID.MACRO_CERTER, "Reward chest: Drift net fishing reward",
        InventoryID.RAIDS_REWARDS, "Reward chest: Chambers of xeric chest",
        InventoryID.TOB_CHESTS, "Reward chest: Theatre of blood chest",
        InventoryID.LOOT_INV_ACCESS, "Reward chest: Wilderness loot chest",
        InventoryID.TOA_CHESTS, "Reward chest: Toa reward chest",
        InventoryID.PMOON_REWARDINV, "Reward chest: Lunar chest",
        InventoryID.COLOSSEUM_REWARDS, "Reward chest: Fortis colosseum reward chest"
    );
    private static final Set<Integer> RECOVERY_INTERFACE_IDS = Set.of(
        InterfaceID.GRAVESTONE_RETRIEVAL,
        InterfaceID.GRAVESTONE_GENERIC,
        InterfaceID.DEATH_OFFICE
    );
    private static final Set<Integer> STORAGE_INTERFACE_IDS = Set.of(
        InterfaceID.BANKMAIN,
        InterfaceID.BANKSIDE,
        InterfaceID.SHARED_BANK,
        InterfaceID.SHARED_BANK_SIDE,
        InterfaceID.CLANS_STORAGE_MAIN,
        InterfaceID.CLANS_STORAGE_SIDE,
        InterfaceID.POH_COSTUMES,
        InterfaceID.POH_COSTUMES_SIDE,
        InterfaceID.RAIDS_STORAGE_PRIVATE,
        InterfaceID.RAIDS_STORAGE_SHARED,
        InterfaceID.RAIDS_STORAGE_SIDE,
        InterfaceID.SEED_VAULT
    );
    private static final Set<String> RECOVERY_TARGET_NAMES = Set.of("death", "grave", "gravestone");
    private static final Set<Integer> BINGO_REWARD_CONTAINER_IDS = new HashSet<>(BINGO_REWARD_CONTAINER_NAMES.keySet());
    private static final Set<String> INVENTORY_LOOT_CHEST_NAMES = Set.of(
        "brimstone chest",
        "crystal chest",
        "larran's big chest",
        "larran's small chest"
    );

    @Inject
    private ParentsGuildConfig config;

    @Inject
    private ConfigManager configManager;

    @Inject
    private Client client;

    @Inject
    private ClientThread clientThread;

    @Inject
    private DrawManager drawManager;

    @Inject
    private ChatIconManager chatIconManager;

    @Inject
    private ItemManager itemManager;

    // Initializes the publisher even when RuneLite's Loot Tracker is disabled.
    @Inject
    private LootManager lootManager;

    @Inject
    private OkHttpClient okHttpClient;

    @Inject
    private Gson gson;

    @Inject
    private Notifier notifier;

    @Inject
    private ClientToolbar clientToolbar;

    @Inject
    private OverlayManager overlayManager;

    private final Map<String, Long> recentDropEventIds = new ConcurrentHashMap<>();
    private final Map<String, Long> seenSubmissionNotificationIds = new ConcurrentHashMap<>();
    private final Map<String, Long> seenCompletionNotificationIds = new ConcurrentHashMap<>();
    private final Map<String, BufferedImage> bingoBoardImageCache = new ConcurrentHashMap<>();
    private final Set<String> boardImageDiskChecked = ConcurrentHashMap.newKeySet();
    private final Set<AsyncBufferedImage> observedItemImages = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean nativeBoardArtworkDirty = new AtomicBoolean();
    private final Map<List<BufferedImage>, BufferedImage> composedMetricImages = new ConcurrentHashMap<>();
    private final Map<List<BufferedImage>, BufferedImage> composedItemImages = new ConcurrentHashMap<>();
    private volatile JsonObject bingoBoardArtworkPayload;
    private final Object xpCheckpointLock = new Object();
    private ScheduledFuture<?> xpCheckpointTask;
    private volatile boolean xpCheckpointStopping;
    private final AtomicBoolean lifetimeLootUploadInFlight = new AtomicBoolean();
    private final AtomicBoolean attendancePairingPollInFlight = new AtomicBoolean();
    private final Set<String> queuedBoardImageUrls = ConcurrentHashMap.newKeySet();
    private final Map<Integer, Long> completedDropItemDenyCache = new ConcurrentHashMap<>();
    private final Map<Integer, Map<Integer, Integer>> rewardContainerSnapshots = new ConcurrentHashMap<>();
    private final Map<Integer, Integer> inventorySnapshot = new LinkedHashMap<>();
    private final Map<Integer, Long> womWarningMarkers = new ConcurrentHashMap<>();
    private final Map<String, Long> metricLocalGains = new ConcurrentHashMap<>();
    private final Map<String, String> metricLocalSessionIds = new ConcurrentHashMap<>();
    private final Map<String, PendingXpMetricBatch> pendingXpMetricBatches = new ConcurrentHashMap<>();
    private final Map<String, String> pendingXpBatchByMetric = new ConcurrentHashMap<>();
    private final Map<String, Integer> lastSkillXpByMetricKey = new ConcurrentHashMap<>();
    private final Map<String, Integer> lastAbsoluteMetricCountByKey = new ConcurrentHashMap<>();
    private final Map<String, Integer> clanChatRankIconIds = new ConcurrentHashMap<>();
    private final Map<String, Long> recentInjectedDiscordMessages = new ConcurrentHashMap<>();
    private final List<QueuedLifetimeLoot> lifetimeLootQueue = new ArrayList<>();
    private final Object lifetimeLootLock = new Object();
    private volatile boolean lifetimeLootStopping;
    private final Set<String> metricWomUpdateReminderTileIds = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean womRefreshInFlight = new AtomicBoolean(false);
    private final AtomicBoolean bingoStatusRefreshInFlight = new AtomicBoolean(false);
    private final AtomicBoolean bingoBoardRefreshInFlight = new AtomicBoolean(false);
    private final AtomicBoolean bingoBoardImageRefreshQueued = new AtomicBoolean(false);
    private final AtomicBoolean locationHeartbeatInFlight = new AtomicBoolean(false);
    private final AtomicBoolean clanChatRelayPollInFlight = new AtomicBoolean(false);
    private final AtomicBoolean pluginSyncInFlight = new AtomicBoolean(false);
    private final AtomicBoolean gameSyncAfterFlight = new AtomicBoolean(false);
    private final AtomicBoolean womBoardUpdateInFlight = new AtomicBoolean(false);
    private volatile long lastConfigWarningAtMillis = 0L;
    private volatile long dropTileEligibilityCacheAtMillis = 0L;
    private volatile Set<Integer> dropTileEligibilityCache = new HashSet<>();
    private volatile Instant pluginStartedAt = Instant.EPOCH;
    private volatile String lastLoggedInRsn = "";
    private volatile String gameAccount = "";
    private int lastPickpocketLootTick = -1;
    private volatile long gameAccountGeneration;
    private volatile NpcInventoryRewardInteraction pendingNpcInventoryRewardInteraction;
    private volatile StorageWithdrawalInteraction pendingStorageWithdrawalInteraction;
    private volatile RecoveryInteraction pendingRecoveryInteraction;
    private volatile long clueStashInteractionExpiresAtMillis;
    private volatile boolean recoveryInterfaceOpen;
    private volatile boolean storageInterfaceOpen;
    private volatile long lastLocationHeartbeatAtMillis;
    private volatile int locationHeartbeatIntervalSeconds = LOCATION_HEARTBEAT_INTERVAL_SECONDS;
    private volatile boolean inventorySnapshotInitialized;
    private volatile long clanChatRelayCursor;
    private volatile boolean clanChatRelayCursorInitialized;
    private volatile String clanChatRelayClanName = "";
    private volatile int clanChatRelayPollSeconds = CLAN_CHAT_RELAY_POLL_SECONDS;
    private volatile int clanChatRelayOutgoingCheckSeconds = 60;
    private volatile long lastClanChatRelayOutgoingCheckAtMillis;
    private volatile boolean clanChatRelayOutgoingActive;
    private volatile PluginSyncMode pluginSyncMode = PluginSyncMode.UNKNOWN;
    private volatile int pluginSyncFailureCount;
    private volatile String bingoBoardRevision = "";
    private volatile String bingoNotificationRevision = "";
    private volatile String pluginSyncSettingsRevision = "";
    private volatile boolean writingPendingXpMetricBatches;
    private volatile int discordChatIconId = -1;
    private volatile WomPanelState womPanelState = WomPanelState.message("Loading WOM events...", "Waiting for first refresh.");
    private volatile String clanPanelRevision = "";
    private volatile String clanPanelRevisionOwner = "";
    private volatile int clanPanelRefreshSeconds;
    private volatile boolean bingoMembershipResolved;
    private volatile BingoOverlayState bingoOverlayState = BingoOverlayState.hidden();
    private volatile BingoBoardState bingoBoardState = BingoBoardState.hidden();
    private volatile long lastBoardSyncMillis;
    private volatile boolean boardSyncError;
    private volatile boolean proofRetrySafe;
    private volatile String proofReceipt = "";
    private volatile String uiFeedback = "";
    private volatile long uiFeedbackVersion;
    private PendingProof pendingProof;

    private static final class PendingProof
    {
        final long generation;
        final String endpoint;
        final String player;
        final BingoBoardCell cell;
        final BingoBoardItem item;
        final String eventId;
        final String capturedAt;
        final byte[] image;
        boolean retryable;

        PendingProof(long generation, String endpoint, String player, BingoBoardCell cell,
            BingoBoardItem item, String eventId, String capturedAt, byte[] image)
        {
            this.generation = generation;
            this.endpoint = endpoint;
            this.player = player;
            this.cell = cell;
            this.item = item;
            this.eventId = eventId;
            this.capturedAt = capturedAt;
            this.image = image;
        }
    }

    String boardSyncStatus()
    {
        final long synced = lastBoardSyncMillis;
        final String sync = synced == 0 ? boardSyncError ? "Website board sync failed; no successful sync yet" : "Website board: not synced"
            : (boardSyncError ? "Website board sync failed; showing last successful sync "
                : System.currentTimeMillis() - synced > 180_000 ? "Website board stale; last successful sync " : "Website board synced ")
                + relativeSyncTime(System.currentTimeMillis() - synced);
        return (womBoardUpdateInFlight.get() ? "WOM account progress: update in progress\n" : "")
            + (gameAccount.isEmpty() && !offlineWomPlayerRsn.isEmpty() ? "Logged out: " + offlineWomPlayerRsn + " (read-only board)\n" : "")
            + sync + (proofReceipt.isEmpty() ? "" : "\nProof: " + proofReceipt);
    }

    String uiFeedback()
    {
        return uiFeedback;
    }

    synchronized void showUiFeedback(String message)
    {
        uiFeedback = cleanText(message);
        final long version = ++uiFeedbackVersion;
        pushPanelState();
        updateBingoBoardPopup();
        final ScheduledExecutorService executor = womExecutor;
        if (executor == null || executor.isShutdown()) return;
        try { executor.schedule(() -> {
            synchronized (this)
            {
                if (uiFeedbackVersion != version) return;
                uiFeedback = "";
            }
            pushPanelState();
            updateBingoBoardPopup();
        }, 10, TimeUnit.SECONDS); }
        catch (java.util.concurrent.RejectedExecutionException ignored) { /* Plugin is shutting down. */ }
    }

    String boardSyncTimestampTooltip()
    {
        final long synced = lastBoardSyncMillis;
        if (synced == 0) return boardSyncError ? "Website board sync failed; no successful sync yet." : "Website board has not synced yet.";
        final String timestamp = DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.MEDIUM)
            .withLocale(java.util.Locale.getDefault()).withZone(java.time.ZoneId.systemDefault())
            .format(Instant.ofEpochMilli(synced));
        return "Last successful website board sync: " + timestamp;
    }

    static String relativeSyncTime(long ageMillis)
    {
        final long seconds = Math.max(0L, ageMillis / 1000L);
        if (seconds < 60) return seconds + "s ago";
        final long minutes = seconds / 60;
        if (minutes < 60) return minutes + "m ago";
        final long hours = minutes / 60;
        if (hours < 24) return hours + "h ago";
        return (hours / 24) + "d ago";
    }

    private synchronized void recordBoardSync(JsonObject payload)
    {
        if ((payload.has("ok") && !jsonBoolean(payload, "ok"))
            || (!(payload.has("active") && payload.has("matched")) && !jsonBoolean(payload, "unchanged")))
        {
            proofRetrySafe = false;
            recordBoardSyncError();
            return;
        }
        proofRetrySafe = supportsProofRetry(payload);
        if (!proofRetrySafe && pendingProof != null && pendingProof.retryable)
        {
            pendingProof = null;
            proofReceipt = "Proof receipt unknown. Safe retry is no longer available.";
        }
        lastBoardSyncMillis = System.currentTimeMillis();
        boardSyncError = false;
        updateBingoBoardPopup();
        pushPanelState();
    }

    private void recordBoardSyncError()
    {
        boardSyncError = true;
        updateBingoBoardPopup();
        pushPanelState();
    }

    static boolean supportsProofRetry(JsonObject board)
    {
        final JsonElement capability = board.get("proofRetrySafe");
        return capability != null && capability.isJsonPrimitive()
            && capability.getAsJsonPrimitive().isBoolean() && capability.getAsBoolean();
    }

    synchronized void retryGameSync()
    {
        final PendingProof proof = pendingProof;
        if (proof != null && proof.retryable && proofRetrySafe && proofContextCurrent(proof))
        {
            proof.retryable = false;
            submitTileProof(proof.endpoint, proof.player, proof.cell, proof.item,
                proof.eventId, proof.capturedAt, proof.image, proof.generation);
        }
        requestBingoBoardRefresh(true);
    }

    private boolean liveGameBoardSync()
    {
        return bingoBoardState.isVisible()
            && (bingoBoardOverlayEnabled || !bingoBoardState.getMetricBaselineWarning().isEmpty());
    }

    private List<BingoBoardCell> womUpdateTiles()
    {
        final BingoBoardState board = bingoBoardState;
        final List<BingoBoardCell> cells = new ArrayList<>();
        if (!board.isVisible()) return cells;
        for (List<BingoBoardCell> row : board.getGrid()) for (BingoBoardCell cell : row)
        {
            if (cell == null || cell.isCompleted() || !cell.isRevealed()
                || !("metric".equals(cell.getTileType()) || "multi_metric".equals(cell.getTileType()))) continue;
            if (board.isChutesLadders())
            {
                final ChutesLaddersState race = board.getRace();
                if (!("active".equals(race.getStatus()) || "preparing".equals(race.getStatus()))
                    || !cell.getTileId().equals(race.getCurrentTileId()) || !cell.getVisitId().equals(race.getVisitId())) continue;
            }
            else if (!cell.isActionable()) continue;
            cells.add(cell);
        }
        return cells;
    }

    boolean canUpdateWomFromBoard()
    {
        final String player = womUpdatePlayerRsn();
        return womExecutor != null && !womExecutor.isShutdown() && !player.isEmpty()
            && (isAttendancePairingConfigured(player) || isOfflineWomContext(player))
            && !womBoardUpdateInFlight.get() && !womUpdateTiles().isEmpty();
    }

    String womUpdateTooltip()
    {
        if (womBoardUpdateInFlight.get()) return "A WOM update is already in progress.";
        final String player = womUpdatePlayerRsn();
        if (player.isEmpty()) return "Log in to identify your account and connect Discord from Profile.";
        if (!isAttendancePairingConfigured(player) && !isOfflineWomContext(player)) return "Connect Discord from Profile to update WOM.";
        if (womUpdateTiles().isEmpty()) return "No eligible metric task is available to update.";
        if (womExecutor == null || womExecutor.isShutdown()) return "WOM updates are unavailable while the plugin is stopped.";
        return "Log out before updating WOM; log back in afterward.";
    }

    private String womUpdatePlayerRsn()
    {
        if (isGameAccount(lastLoggedInRsn)) return lastLoggedInRsn;
        return isOfflineWomContext(offlineWomPlayerRsn) ? offlineWomPlayerRsn : "";
    }

    private boolean isOfflineWomContext(String player)
    {
        return gameAccount.isEmpty() && !cleanText(player).isEmpty()
            && sameNormalizedName(player, offlineWomPlayerRsn)
            && !offlineWomPairingId.isEmpty() && offlineWomPairingId.equals(attendancePairingId())
            && !attendancePairingSecret().isEmpty()
            && sameNormalizedName(player, configManager.getConfiguration("parentsguild", "attendancePairingRsn"));
    }

    private boolean isBoardReadContextCurrent(String player, long generation)
    {
        return generation == gameAccountGeneration && (isGameAccount(player) || isOfflineWomContext(player));
    }

    boolean gameActionsAvailable()
    {
        return !gameAccount.isEmpty() && client.getGameState() == GameState.LOGGED_IN;
    }

    private Component dialogParent()
    {
        return bingoBoardPopup != null && bingoBoardPopup.isVisible() ? bingoBoardPopup : womPanel;
    }

    void updateWomFromBoard()
    {
        SwingUtilities.invokeLater(() -> {
            if (!canUpdateWomFromBoard()) return;
            final String player = womUpdatePlayerRsn();
            final long generation = gameAccountGeneration;
            final List<BingoBoardCell> cells = womUpdateTiles();
            if (cells.isEmpty()) return;
            BingoBoardCell selected = cells.get(0);
            if (cells.size() > 1)
            {
                final List<String> labels = new ArrayList<>();
                for (int index = 0; index < cells.size(); index++) labels.add((index + 1) + ". " + cells.get(index).getLabel());
                final Object choice = JOptionPane.showInputDialog(dialogParent(), ParentsGuildUi.dialogMessage("Choose a metric tile to update:"), "Update WOM",
                    JOptionPane.PLAIN_MESSAGE, null, labels.toArray(), labels.get(0));
                if (choice == null) return;
                selected = cells.get(labels.indexOf(choice));
            }
            if (!gameAccount.isEmpty())
            {
                final int confirmed = JOptionPane.showOptionDialog(dialogParent(),
                    ParentsGuildUi.dialogMessage("Log out first so Hiscores can publish your XP and KC.\n"
                        + "Update WOM stays available on the login screen; log back in after the update.\n\n"
                        + "If you have already logged out since earning this progress, you can update now."),
                    "Update Wise Old Man", JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null,
                    new String[]{"Update WOM", "Cancel"}, "Cancel");
                if (confirmed != 0) return;
            }
            final BingoBoardCell cell = selected;
            clientThread.invoke(() -> {
                final String base = resolveEndpointBase(config.websiteBaseUrl());
                if (base.isEmpty() || !isBoardReadContextCurrent(player, generation)
                    || !canUpdateWomFromBoard()
                    || womUpdateTiles().stream().noneMatch(current -> current.getTileId().equals(cell.getTileId())
                        && current.getVisitId().equals(cell.getVisitId()))
                    || !womBoardUpdateInFlight.compareAndSet(false, true)) return;
                final JsonObject payload = new JsonObject();
                payload.addProperty("playerRsn", player);
                payload.addProperty("tileId", cell.getTileId());
                payload.addProperty("pairingId", attendancePairingId());
                payload.addProperty("pairingSecret", attendancePairingSecret());
                pushPanelState();
                updateBingoBoardPopup();
                postJsonObjectAsync(base + "/api/integrations/bingo-wom-update.php", payload, response -> {
                    if (!isBoardReadContextCurrent(player, generation)) return;
                    womBoardUpdateInFlight.set(false);
                    requestBingoBoardRefresh(true);
                    pushPanelState();
                    updateBingoBoardPopup();
                    if (jsonBoolean(response, "baselinePending")) SwingUtilities.invokeLater(() -> {
                        if (generation == gameAccountGeneration) JOptionPane.showMessageDialog(dialogParent(),
                            ParentsGuildUi.dialogMessage(firstNonBlank(jsonString(response, "message"), "WOM updated. Refreshing your board.")),
                            "Update WOM", JOptionPane.INFORMATION_MESSAGE);
                    });
                }, error -> {
                    if (!isBoardReadContextCurrent(player, generation)) return;
                    womBoardUpdateInFlight.set(false);
                    pushPanelState();
                    updateBingoBoardPopup();
                    SwingUtilities.invokeLater(() -> {
                        if (generation == gameAccountGeneration) JOptionPane.showMessageDialog(dialogParent(),
                            ParentsGuildUi.dialogMessage(firstNonBlank(error.getMessage(), "Unable to update WOM.")), "Update WOM", JOptionPane.ERROR_MESSAGE);
                    });
                });
            });
        });
    }
    private volatile String bingoBoardCachedPayload = "";
    private volatile boolean bingoBoardOverlayEnabled = false;
    private final Object attendanceLock = new Object();
    private volatile Map<String, String> attendanceRosterNames = Collections.emptyMap();
    private volatile AttendanceSessionState attendanceSession = AttendanceSessionState.inactive();
    private volatile String attendancePairingStatus = "";
    private volatile String offlineWomPlayerRsn = "";
    private volatile String offlineWomPairingId = "";
    private volatile String attendancePairingRequestId = "";
    private volatile String attendancePairingSecret = "";
    private volatile long attendancePairingAttempt;
    private volatile String verifiedAttendancePairingId = "";
    private volatile int unreadPluginNotifications;
    private final AtomicBoolean connectedWebsiteOpening = new AtomicBoolean();
    private volatile boolean attendancePairingChecking;
    private long attendanceCaptureTick;
    private ScheduledExecutorService womExecutor;
    private ScheduledExecutorService clanChatRelayExecutor;
    private ScheduledFuture<?> womRefreshTask;
    private ScheduledFuture<?> bingoStatusTask;
    private ScheduledFuture<?> bingoBoardTask;
    private ScheduledFuture<?> locationHeartbeatTask;
    private ScheduledFuture<?> locationSettingsTask;
    private ScheduledFuture<?> clanChatRelayTask;
    private ScheduledFuture<?> pluginSyncTask;
    private ScheduledFuture<?> lifetimeLootFlushTask;
    private ScheduledFuture<?> attendancePairingPollTask;
    private ParentsGuildPanel womPanel;
    private NavigationButton womNavigationButton;
    private ParentsGuildBingoOverlay bingoOverlay;
    private ParentsGuildBoardPopup bingoBoardPopup;

    // Lifecycle

    @Provides
    ParentsGuildConfig provideConfig(ConfigManager configManager)
    {
        return configManager.getConfig(ParentsGuildConfig.class);
    }

    @Override
    protected void startUp()
    {
        recentDropEventIds.clear();
        synchronized (lifetimeLootLock)
        {
            lifetimeLootQueue.clear();
        }
        seenSubmissionNotificationIds.clear();
        seenCompletionNotificationIds.clear();
        bingoBoardImageCache.clear();
        boardImageDiskChecked.clear();
        observedItemImages.clear();
        composedMetricImages.clear();
        composedItemImages.clear();
        bingoBoardArtworkPayload = null;
        xpCheckpointStopping = false;
        lifetimeLootUploadInFlight.set(false);
        queuedBoardImageUrls.clear();
        completedDropItemDenyCache.clear();
        rewardContainerSnapshots.clear();
        inventorySnapshot.clear();
        pendingNpcInventoryRewardInteraction = null;
        pendingStorageWithdrawalInteraction = null;
        pendingRecoveryInteraction = null;
        clueStashInteractionExpiresAtMillis = 0L;
        recoveryInterfaceOpen = false;
        storageInterfaceOpen = false;
        inventorySnapshotInitialized = false;
        womWarningMarkers.clear();
        metricLocalGains.clear();
        metricLocalSessionIds.clear();
        pendingXpMetricBatches.clear();
        pendingXpBatchByMetric.clear();
        metricWomUpdateReminderTileIds.clear();
        lastSkillXpByMetricKey.clear();
        lastAbsoluteMetricCountByKey.clear();
        lastConfigWarningAtMillis = 0L;
        dropTileEligibilityCacheAtMillis = 0L;
        dropTileEligibilityCache = new HashSet<>();
        pluginStartedAt = Instant.now();
        lastLoggedInRsn = "";
        womRefreshInFlight.set(false);
        bingoStatusRefreshInFlight.set(false);
        bingoBoardRefreshInFlight.set(false);
        bingoBoardImageRefreshQueued.set(false);
        locationHeartbeatInFlight.set(false);
        clanChatRelayPollInFlight.set(false);
        clanChatRankIconIds.clear();
        recentInjectedDiscordMessages.clear();
        discordChatIconId = -1;
        lastLocationHeartbeatAtMillis = 0L;
        locationHeartbeatIntervalSeconds = LOCATION_HEARTBEAT_INTERVAL_SECONDS;
        clanChatRelayCursor = 0L;
        clanChatRelayCursorInitialized = false;
        clanChatRelayClanName = "";
        clanChatRelayOutgoingCheckSeconds = 60;
        lastClanChatRelayOutgoingCheckAtMillis = 0L;
        clanChatRelayOutgoingActive = false;
        pluginSyncMode = PluginSyncMode.UNKNOWN;
        pluginSyncFailureCount = 0;
        bingoBoardRevision = "";
        bingoNotificationRevision = "";
        pluginSyncSettingsRevision = "";
        writingPendingXpMetricBatches = false;
        pluginSyncInFlight.set(false);
        womPanelState = WomPanelState.message("Loading WOM events...", "Waiting for first refresh.");
        clanPanelRevision = "";
        clanPanelRevisionOwner = "";
        clanPanelRefreshSeconds = 0;
        bingoMembershipResolved = false;
        bingoOverlayState = BingoOverlayState.hidden();
        bingoBoardState = BingoBoardState.hidden();
        bingoBoardCachedPayload = "";
        bingoBoardArtworkPayload = null;
        bingoBoardOverlayEnabled = false;
        attendanceRosterNames = Collections.emptyMap();
        attendanceSession = AttendanceSessionState.inactive();
        attendanceCaptureTick = 0L;
        womExecutor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            final Thread thread = new Thread(runnable, "parentsguild-wom");
            thread.setDaemon(true);
            return thread;
        });
        clanChatRelayExecutor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            final Thread thread = new Thread(runnable, "parentsguild-clan-chat");
            thread.setDaemon(true);
            return thread;
        });
        loadPendingXpMetricBatches();
        lifetimeLootStopping = false;
        loadPendingLifetimeLoot();
        final ScheduledExecutorService executor = womExecutor;
        SwingUtilities.invokeLater(() -> {
            if (womExecutor == executor)
            {
                womPanel = new ParentsGuildPanel(this);
                womNavigationButton = buildNavigationButton();
                clientToolbar.addNavigation(womNavigationButton);
                womPanel.updateState(womPanelState);
            }
        });
        bingoOverlay = new ParentsGuildBingoOverlay(this);
        overlayManager.add(bingoOverlay);
        pushPanelState();
        clientThread.invoke(() -> {
            if (client.getGameState() == GameState.LOGGED_IN)
            {
                lastLoggedInRsn = currentLocalPlayerName();
                setGameAccount(lastLoggedInRsn);
                seedSkillXpBaselines();
                restorePendingXpLocalGainsForPlayer(lastLoggedInRsn);
                requestLoginInitialSync();
            }
            else
            {
                schedulePluginSyncAfter(PLUGIN_SYNC_IDLE_SECONDS);
            }
        });
    }

    @Override
    protected void shutDown()
    {
        synchronized (this)
        {
            pendingProof = null;
            proofRetrySafe = false;
            proofReceipt = "";
            uiFeedback = "";
            uiFeedbackVersion++;
        }
        synchronized (this)
        {
            xpCheckpointStopping = true;
            if (xpCheckpointTask != null) xpCheckpointTask.cancel(false);
            xpCheckpointTask = null;
        }
        synchronized (lifetimeLootLock)
        {
            lifetimeLootStopping = true;
            persistPendingLifetimeLoot();
        }
        setGameAccount("");
        persistPendingXpMetricBatches(true);
        recentDropEventIds.clear();
        seenSubmissionNotificationIds.clear();
        seenCompletionNotificationIds.clear();
        queuedBoardImageUrls.clear();
        rewardContainerSnapshots.clear();
        inventorySnapshot.clear();
        pendingNpcInventoryRewardInteraction = null;
        pendingStorageWithdrawalInteraction = null;
        pendingRecoveryInteraction = null;
        clueStashInteractionExpiresAtMillis = 0L;
        recoveryInterfaceOpen = false;
        storageInterfaceOpen = false;
        inventorySnapshotInitialized = false;
        womWarningMarkers.clear();
        metricLocalGains.clear();
        metricLocalSessionIds.clear();
        pendingXpMetricBatches.clear();
        pendingXpBatchByMetric.clear();
        metricWomUpdateReminderTileIds.clear();
        lastSkillXpByMetricKey.clear();
        lastAbsoluteMetricCountByKey.clear();
        lastLoggedInRsn = "";
        womRefreshInFlight.set(false);
        bingoStatusRefreshInFlight.set(false);
        bingoBoardRefreshInFlight.set(false);
        bingoBoardImageRefreshQueued.set(false);
        locationHeartbeatInFlight.set(false);
        clanChatRelayPollInFlight.set(false);
        pluginSyncInFlight.set(false);
        clanChatRankIconIds.clear();
        recentInjectedDiscordMessages.clear();
        discordChatIconId = -1;
        lastLocationHeartbeatAtMillis = 0L;
        locationHeartbeatIntervalSeconds = LOCATION_HEARTBEAT_INTERVAL_SECONDS;
        clanChatRelayCursor = 0L;
        clanChatRelayCursorInitialized = false;
        clanChatRelayClanName = "";
        clanChatRelayOutgoingCheckSeconds = 60;
        lastClanChatRelayOutgoingCheckAtMillis = 0L;
        clanChatRelayOutgoingActive = false;
        clanPanelRevision = "";
        clanPanelRevisionOwner = "";
        clanPanelRefreshSeconds = 0;
        bingoMembershipResolved = false;
        bingoOverlayState = BingoOverlayState.hidden();
        bingoBoardState = BingoBoardState.hidden();
        bingoBoardCachedPayload = "";
        bingoBoardOverlayEnabled = false;
        pluginSyncMode = PluginSyncMode.UNKNOWN;
        pluginSyncFailureCount = 0;
        bingoBoardRevision = "";
        bingoNotificationRevision = "";
        pluginSyncSettingsRevision = "";
        if (pluginSyncTask != null)
        {
            pluginSyncTask.cancel(true);
            pluginSyncTask = null;
        }
        if (lifetimeLootFlushTask != null)
        {
            lifetimeLootFlushTask.cancel(true);
            lifetimeLootFlushTask = null;
        }
        if (attendancePairingPollTask != null)
        {
            attendancePairingPollTask.cancel(true);
            attendancePairingPollTask = null;
        }
        if (womRefreshTask != null)
        {
            womRefreshTask.cancel(true);
            womRefreshTask = null;
        }
        if (bingoStatusTask != null)
        {
            bingoStatusTask.cancel(true);
            bingoStatusTask = null;
        }
        if (bingoBoardTask != null)
        {
            bingoBoardTask.cancel(true);
            bingoBoardTask = null;
        }
        if (locationHeartbeatTask != null)
        {
            locationHeartbeatTask.cancel(true);
            locationHeartbeatTask = null;
        }
        if (locationSettingsTask != null)
        {
            locationSettingsTask.cancel(true);
            locationSettingsTask = null;
        }
        if (clanChatRelayTask != null)
        {
            clanChatRelayTask.cancel(true);
            clanChatRelayTask = null;
        }
        if (womExecutor != null)
        {
            womExecutor.shutdownNow();
            womExecutor = null;
        }
        if (clanChatRelayExecutor != null)
        {
            clanChatRelayExecutor.shutdownNow();
            clanChatRelayExecutor = null;
        }
        if (womNavigationButton != null)
        {
            clientToolbar.removeNavigation(womNavigationButton);
            womNavigationButton = null;
        }
        if (bingoOverlay != null)
        {
            overlayManager.remove(bingoOverlay);
            bingoOverlay = null;
        }
        closeBingoBoardPopup();
        womPanel = null;
    }

    // RuneLite event hooks

    @Subscribe
    public void onConfigChanged(ConfigChanged event)
    {
        if (!"parentsguild".equals(event.getGroup()) || XP_BATCHES_CONFIG_KEY.equals(event.getKey())
            || LIFETIME_LOOT_CONFIG_KEY.equals(event.getKey()))
        {
            return;
        }
        if (event.getKey().startsWith("attendancePairing"))
        {
            pushPanelState();
            return;
        }
        if ("websiteBaseUrl".equals(event.getKey())) setGameAccount("");

        if (pluginSyncMode == PluginSyncMode.LEGACY)
        {
            startLegacyPolling();
            requestWomRefresh(true);
            requestBingoStatusRefresh(true);
            return;
        }
        requestPluginSync(true);
    }

    @Subscribe
    public void onGameStateChanged(GameStateChanged event)
    {
        if (event.getGameState() == GameState.LOGGED_IN)
        {
            clientThread.invokeLater(() -> {
                if (client.getGameState() != GameState.LOGGED_IN)
                {
                    return true;
                }
                final String playerRsn = currentLocalPlayerName();
                if (playerRsn.isEmpty())
                {
                    return false;
                }
                setGameAccount(playerRsn);
                seedSkillXpBaselines();
                restorePendingXpLocalGainsForPlayer(playerRsn);
                requestLoginInitialSync();
                pushPanelState();
                return true;
            });
            return;
        }

        if (event.getGameState() == GameState.LOGIN_SCREEN || event.getGameState() == GameState.HOPPING)
        {
            inventorySnapshot.clear();
            pendingNpcInventoryRewardInteraction = null;
            pendingStorageWithdrawalInteraction = null;
            pendingRecoveryInteraction = null;
            recoveryInterfaceOpen = false;
            storageInterfaceOpen = false;
            inventorySnapshotInitialized = false;
            metricLocalGains.clear();
            metricLocalSessionIds.clear();
            lastSkillXpByMetricKey.clear();
            lastAbsoluteMetricCountByKey.clear();
            metricWomUpdateReminderTileIds.clear();
            final String playerRsn = cleanText(lastLoggedInRsn);
            if (!playerRsn.isEmpty() && config.submitWomRefreshOnLogout())
            {
                requestWomPlayerUpdate(playerRsn);
            }
            retainBoardForLogout();
            verifiedAttendancePairingId = "";
            pushPanelState();
            clanPanelRevision = "";
            clanPanelRevisionOwner = "";
            clanPanelRefreshSeconds = 0;
        }
    }

    @Subscribe
    public void onGameTick(GameTick event)
    {
        if (!attendanceSession.isActive() || client.getGameState() != GameState.LOGGED_IN)
        {
            return;
        }
        if (++attendanceCaptureTick % 10L == 0L)
        {
            captureVisibleAttendanceMembers();
        }
    }

    @Subscribe
    public void onStatChanged(StatChanged event)
    {
        handleStatChanged(event);
    }

    @Subscribe
    public void onChatMessage(ChatMessage event)
    {
        if ((event.getType() == ChatMessageType.GAMEMESSAGE || event.getType() == ChatMessageType.SPAM)
            && cleanText(Text.removeTags(event.getMessage())).matches("You pick (the )?.+'s? pocket.*"))
        {
            lastPickpocketLootTick = client.getTickCount();
        }
        handleMetricChatMessage(event);
        handleClanChatRelayOutgoing(event);
    }

    private void seedSkillXpBaselines()
    {
        for (Skill skill : Skill.values())
        {
            if (skill != Skill.OVERALL)
            {
                lastSkillXpByMetricKey.putIfAbsent(metricKeyForSkill(skill), Math.max(0, client.getSkillExperience(skill)));
            }
        }
    }

    private void handleStatChanged(StatChanged event)
    {
        if (!config.enableBingoMetricTracking() || client.getGameState() != GameState.LOGGED_IN || event == null)
        {
            return;
        }

        final String skillMetricKey = metricKeyForSkill(event.getSkill());
        if (skillMetricKey.isEmpty())
        {
            return;
        }

        final int currentXp = Math.max(0, event.getXp());
        final Integer previousXp = lastSkillXpByMetricKey.put(skillMetricKey, currentXp);
        if (previousXp == null || currentXp <= previousXp)
        {
            return;
        }

        final long gained = currentXp - previousXp;
        // XP changes are frequent. Queue the cumulative checkpoint so the next
        // unified poll can submit one idempotent update per metric tile.
        queueXpMetricDelta(skillMetricKey, gained, event.getSkill().getName() + " XP");
        queueXpMetricDelta("computed:overall_xp", gained, "Overall XP");
    }

    private void handleMetricChatMessage(ChatMessage event)
    {
        if (!config.enableBingoMetricTracking() || client.getGameState() != GameState.LOGGED_IN || event == null)
        {
            return;
        }
        if (event.getType() != ChatMessageType.GAMEMESSAGE && event.getType() != ChatMessageType.SPAM)
        {
            return;
        }

        final String message = cleanText(event.getMessage());
        final String normalized = normalizeName(message);
        if (normalized.startsWith("your ") && normalized.contains(" kill count is:"))
        {
            final int nameStart = "your ".length();
            final int nameEnd = normalized.indexOf(" kill count is:");
            final String bossName = normalized.substring(nameStart, nameEnd).trim();
            final int count = parseTrailingCount(normalized.substring(nameEnd + " kill count is:".length()));
            if (!bossName.isEmpty() && count > 0)
            {
                applyAbsoluteMetricCount("boss:" + metricKeySlug(bossName), count, bossName + " KC");
            }
            return;
        }

        if (normalized.startsWith("you have completed ") && normalized.contains(" treasure trail"))
        {
            final int count = parseFirstCount(normalized.substring("you have completed ".length()));
            final String tier = clueTierFromMessage(normalized);
            if (count > 0 && !tier.isEmpty())
            {
                applyAbsoluteMetricCount("activity:clue_scrolls_" + tier, count, tier + " clues");
            }
        }
    }

    private void handleClanChatRelayOutgoing(ChatMessage event)
    {
        if (event == null || clanChatRelayExecutor == null)
        {
            return;
        }

        String senderName = cleanText(event.getName());
        if (senderName.isEmpty())
        {
            senderName = cleanText(event.getSender());
        }
        final String message = cleanText(event.getMessage());
        final boolean memberMessage = (event.getType() == ChatMessageType.CLAN_CHAT || event.getType() == ChatMessageType.CLAN_GUEST_CHAT)
            && isConfiguredClanChatChannel(event.getType());
        final boolean achievementBroadcast = event.getType() == ChatMessageType.CLAN_MESSAGE
            && isConfiguredClanChatChannel(ChatMessageType.CLAN_CHAT)
            && !isClanChatInstruction(message)
            && !isGroupIronmanAnnouncement(message);
        if ((!memberMessage && !achievementBroadcast) || message.isEmpty() || isRecentInjectedDiscordMessage(senderName, message) || (memberMessage && senderName.isEmpty()))
        {
            return;
        }

        final String endpoint = resolveClanChatRelayEndpoint();
        if (endpoint.isEmpty() || !clanChatRelayOutgoingActive)
        {
            return;
        }

        final String relayRsn = currentLocalPlayerName();
        final String resolvedSenderName = senderName;
        clanChatRelayExecutor.execute(() -> submitClanChatRelayMessage(endpoint, achievementBroadcast ? "Clan Achievement" : resolvedSenderName, message, achievementBroadcast, relayRsn));
    }

    private static boolean isClanChatInstruction(String message)
    {
        final String normalized = normalizeName(message);
        return normalized.startsWith("to talk in your clan's channel");
    }

    private static boolean isGroupIronmanAnnouncement(String message)
    {
        final String normalized = normalizeName(message);
        return normalized.contains("group ironman") || normalized.contains("groupim");
    }

    private boolean isConfiguredClanChatChannel(ChatMessageType type)
    {
        final String expectedName = clanChatRelayClanName;
        if (expectedName.isEmpty())
        {
            return false;
        }

        final ClanChannel channel = type == ChatMessageType.CLAN_GUEST_CHAT
            ? client.getGuestClanChannel()
            : client.getClanChannel();
        return channel != null && expectedName.equals(normalizeName(channel.getName()));
    }

    private void submitClanChatRelayMessage(String endpoint, String senderName, String message, boolean system, String relayRsn)
    {
        final JsonObject payload = new JsonObject();
        payload.addProperty("source", "plugin");
        payload.addProperty("senderName", senderName);
        payload.addProperty("message", message);
        payload.addProperty("system", system);
        payload.addProperty("relayRsn", relayRsn);
        final Request request = new Request.Builder()
            .url(endpoint)
            .header("Accept", "application/json")
            .post(RequestBody.create(JSON, gson.toJson(payload)))
            .build();

        try (Response response = okHttpClient.newCall(request).execute())
        {
            if (!response.isSuccessful() && config.debug())
            {
                log.debug("Clan chat relay returned HTTP {}", response.code());
            }
        }
        catch (IOException ex)
        {
            if (config.debug())
            {
                log.debug("Clan chat relay submission failed", ex);
            }
        }
    }

    private void applyAbsoluteMetricCount(String metricKey, int absoluteCount, String sourceLabel)
    {
        final String cleanedMetricKey = cleanText(metricKey);
        if (cleanedMetricKey.isEmpty() || absoluteCount <= 0)
        {
            return;
        }

        final Integer previousCount = lastAbsoluteMetricCountByKey.get(cleanedMetricKey);
        if (previousCount != null && absoluteCount <= previousCount)
        {
            return;
        }
        lastAbsoluteMetricCountByKey.put(cleanedMetricKey, absoluteCount);
        // A cumulative KC/clue count can include activity from before this landing.
        final long gained = bingoBoardState.isChutesLadders() || previousCount == null
            ? 1L : absoluteCount - previousCount;
        applyMetricDelta(cleanedMetricKey, gained, sourceLabel);
    }

    private void applyMetricDelta(String metricKey, long gained, String sourceLabel)
    {
        if (gained <= 0L)
        {
            return;
        }

        final String playerRsn = currentLocalPlayerName();
        final String endpoint = resolveBingoMetricEndpoint();
        if (playerRsn.isEmpty() || endpoint.isEmpty())
        {
            return;
        }

        final List<BingoBoardCell> matchingTiles = activeMetricTiles(metricKey);
        if (matchingTiles.isEmpty())
        {
            return;
        }

        for (BingoBoardCell cell : matchingTiles)
        {
            final String tileId = cleanText(cell.getTileId());
            if (tileId.isEmpty() || cell.isCompleted() || cell.getTargetValue() <= 0L)
            {
                continue;
            }

            final long localGain = metricLocalGains.merge(metricProgressKey(cell), gained, Long::sum);
            metricSessionIdFor(cell);
            final long pluginProgress = cell.getRequiredCompletions() > 1
                ? localGain
                : Math.max(0L, cell.getProgressValue()) + localGain;
            submitMetricClaim(endpoint, playerRsn, cell, pluginProgress, localGain, sourceLabel);
            maybeRemindWomUpdateRequired(cell, pluginProgress);
        }
    }

    private synchronized void queueXpMetricDelta(String metricKey, long gained, String sourceLabel)
    {
        if (gained <= 0L)
        {
            return;
        }

        final String playerRsn = currentLocalPlayerName();
        if (playerRsn.isEmpty())
        {
            return;
        }

        final List<BingoBoardCell> matchingTiles = activeMetricTiles(metricKey);
        if (matchingTiles.isEmpty())
        {
            return;
        }

        final long now = System.currentTimeMillis();
        for (BingoBoardCell cell : matchingTiles)
        {
            final String tileId = cleanText(cell.getTileId());
            final String cleanedMetricKey = cleanText(cell.getMetricKey());
            if (tileId.isEmpty() || cleanedMetricKey.isEmpty() || !canSubmitToTile(cell, playerRsn) || cell.getTargetValue() <= 0L)
            {
                continue;
            }

            if (cell.isChutesLadders() && pluginSyncMode == PluginSyncMode.LEGACY)
            {
                final long localGain = metricLocalGains.merge(metricProgressKey(cell), gained, Long::sum);
                metricSessionIdFor(cell);
                submitMetricClaim(resolveBingoMetricEndpoint(), playerRsn, cell,
                    Math.max(0L, cell.getProgressValue()) + localGain, localGain, sourceLabel);
                continue;
            }
            final long localGain = metricLocalGains.merge(metricProgressKey(cell), gained, Long::sum);
            final String metricSessionId = metricSessionIdFor(cell);
            final long pluginProgress = cell.getRequiredCompletions() > 1
                ? localGain
                : Math.max(0L, cell.getProgressValue()) + localGain;
            final String metricBatchKey = xpMetricBatchKey(playerRsn, metricProgressKey(cell), cleanedMetricKey, cell.getTargetValue());
            final String existingEventId = pendingXpBatchByMetric.get(metricBatchKey);
            final PendingXpMetricBatch existing = existingEventId == null ? null : pendingXpMetricBatches.get(existingEventId);

            if (existing != null && !existing.attempted && metricSessionId.equals(cleanText(existing.metricSessionId)))
            {
                existing.gainedValue = localGain;
                existing.pluginProgressValue = pluginProgress;
                existing.metricLabel = firstNonBlank(cell.getMetricLabel(), cell.getLabel(), sourceLabel);
                existing.dueAtMillis = now;
            }
            else
            {
                final PendingXpMetricBatch batch = new PendingXpMetricBatch();
                batch.eventId = UUID.randomUUID().toString();
                batch.metricBatchKey = metricBatchKey;
                batch.playerRsn = playerRsn;
                batch.tileId = tileId;
                batch.visitId = cell.getVisitId();
                batch.metricKey = cleanedMetricKey;
                batch.metricLabel = firstNonBlank(cell.getMetricLabel(), cell.getLabel(), sourceLabel);
                batch.metricSessionId = metricSessionId;
                batch.gainedValue = localGain;
                batch.pluginProgressValue = pluginProgress;
                batch.targetValue = cell.getTargetValue();
                batch.capturedAtUtc = CAPTURED_AT_FORMAT.format(Instant.now().truncatedTo(ChronoUnit.SECONDS));
                batch.createdAtMillis = now;
                batch.dueAtMillis = now;
                pendingXpMetricBatches.put(batch.eventId, batch);
                pendingXpBatchByMetric.put(metricBatchKey, batch.eventId);
            }
            maybeRemindWomUpdateRequired(cell, pluginProgress);
        }
        schedulePendingXpMetricPersistence();
    }

    private synchronized JsonArray dueXpMetricBatches(String playerRsn, long now)
    {
        final JsonArray batches = new JsonArray();
        final List<PendingXpMetricBatch> pending = new ArrayList<>(pendingXpMetricBatches.values());
        pending.sort((left, right) -> Long.compare(left.createdAtMillis, right.createdAtMillis));
        for (PendingXpMetricBatch batch : pending)
        {
            if (batches.size() >= 50 || batch == null || !sameNormalizedName(batch.playerRsn, playerRsn))
            {
                continue;
            }

            if (cleanText(batch.visitId).isEmpty()
                ? !bingoBoardState.isVisible() || bingoBoardState.isChutesLadders()
                : !isCurrentVisit(batch.tileId, batch.visitId))
            {
                continue;
            }
            batch.inFlight = true;
            batch.attempted = true;
            final JsonObject payload = new JsonObject();
            payload.addProperty("eventId", batch.eventId);
            if (!cleanText(batch.metricSessionId).isEmpty())
            {
                payload.addProperty("metricSessionId", batch.metricSessionId);
            }
            payload.addProperty("tileId", batch.tileId);
            if (!cleanText(batch.visitId).isEmpty())
            {
                payload.addProperty("visitId", batch.visitId);
            }
            payload.addProperty("metricKey", batch.metricKey);
            payload.addProperty("metricLabel", batch.metricLabel);
            payload.addProperty("gainedValue", batch.gainedValue);
            payload.addProperty("pluginProgressValue", batch.pluginProgressValue);
            payload.addProperty("targetValue", batch.targetValue);
            payload.addProperty("capturedAtUtc", batch.capturedAtUtc);
            batches.add(payload);
        }
        if (batches.size() > 0)
        {
            schedulePendingXpMetricPersistence();
        }
        return batches;
    }

    private synchronized void applyXpMetricBatchResults(JsonArray results)
    {
        boolean changed = false;
        for (JsonElement element : results)
        {
            if (!element.isJsonObject())
            {
                continue;
            }

            final JsonObject result = element.getAsJsonObject();
            final String eventId = cleanText(jsonString(result, "eventId"));
            final PendingXpMetricBatch batch = eventId.isEmpty() ? null : pendingXpMetricBatches.get(eventId);
            if (batch == null)
            {
                continue;
            }

            if (jsonBoolean(result, "accepted") || !jsonBoolean(result, "retry"))
            {
                pendingXpMetricBatches.remove(eventId);
                pendingXpBatchByMetric.remove(batch.metricBatchKey, eventId);
            }
            else
            {
                batch.inFlight = false;
            }
            changed = true;
        }
        if (changed)
        {
            schedulePendingXpMetricPersistence();
        }
    }

    private synchronized void loadPendingXpMetricBatches()
    {
        if (configManager == null)
        {
            return;
        }

        final String stored = configManager.getConfiguration("parentsguild", XP_BATCHES_CONFIG_KEY);
        if (stored == null || stored.trim().isEmpty())
        {
            return;
        }

        try
        {
            final JsonElement parsed = gson.fromJson(stored, JsonElement.class);
            if (parsed == null || !parsed.isJsonArray())
            {
                return;
            }

            loadPendingXpMetricBatches(parsed.getAsJsonArray());
        }
        catch (RuntimeException ex)
        {
            log.warn("Discarding unreadable pending ParentsGuild XP metric batches", ex);
            pendingXpMetricBatches.clear();
            pendingXpBatchByMetric.clear();
        }
    }

    private synchronized void loadPendingXpMetricBatches(JsonArray batches)
    {
        for (JsonElement element : batches)
        {
            if (!element.isJsonObject())
            {
                continue;
            }

            final PendingXpMetricBatch batch = gson.fromJson(element, PendingXpMetricBatch.class);
            if (!isValidPendingXpMetricBatch(batch))
            {
                continue;
            }

            batch.inFlight = false;
            batch.attempted = true;
            pendingXpMetricBatches.put(batch.eventId, batch);
            final String currentEventId = pendingXpBatchByMetric.get(batch.metricBatchKey);
            final PendingXpMetricBatch current = currentEventId == null ? null : pendingXpMetricBatches.get(currentEventId);
            if (current == null || batch.createdAtMillis >= current.createdAtMillis)
            {
                pendingXpBatchByMetric.put(batch.metricBatchKey, batch.eventId);
            }
        }
    }

    private synchronized void restorePendingXpLocalGainsForPlayer(String playerRsn)
    {
        metricLocalGains.clear();
        metricLocalSessionIds.clear();
        final String normalizedPlayerRsn = normalizeName(playerRsn);
        if (normalizedPlayerRsn.isEmpty())
        {
            return;
        }
        final Map<String, PendingXpMetricBatch> newestBatchByProgressKey = new HashMap<>();
        for (PendingXpMetricBatch batch : pendingXpMetricBatches.values())
        {
            if (batch != null && normalizedPlayerRsn.equals(normalizeName(batch.playerRsn)))
            {
                final String key = cleanText(batch.visitId).isEmpty() ? batch.tileId : batch.tileId + "|" + batch.visitId;
                final PendingXpMetricBatch newest = newestBatchByProgressKey.get(key);
                if (newest == null || batch.createdAtMillis > newest.createdAtMillis
                    || (batch.createdAtMillis == newest.createdAtMillis
                        && cleanText(batch.metricSessionId).compareTo(cleanText(newest.metricSessionId)) > 0))
                {
                    newestBatchByProgressKey.put(key, batch);
                }
            }
        }
        for (PendingXpMetricBatch batch : pendingXpMetricBatches.values())
        {
            if (batch == null || !normalizedPlayerRsn.equals(normalizeName(batch.playerRsn)))
            {
                continue;
            }
            final String key = cleanText(batch.visitId).isEmpty() ? batch.tileId : batch.tileId + "|" + batch.visitId;
            final PendingXpMetricBatch newest = newestBatchByProgressKey.get(key);
            if (newest != null && Objects.equals(cleanText(batch.metricSessionId), cleanText(newest.metricSessionId)))
            {
                metricLocalGains.merge(key, batch.gainedValue, Math::max);
            }
        }
        newestBatchByProgressKey.forEach((key, batch) ->
            metricLocalSessionIds.put(key, cleanText(batch.metricSessionId)));
    }

    private synchronized void schedulePendingXpMetricPersistence()
    {
        if (xpCheckpointStopping || configManager == null || womExecutor == null || xpCheckpointTask != null) return;
        xpCheckpointTask = womExecutor.schedule(() -> {
            synchronized (this) { xpCheckpointTask = null; }
            persistPendingXpMetricBatches(false);
        }, 250, TimeUnit.MILLISECONDS);
    }

    private void persistPendingXpMetricBatches(boolean shutdown)
    {
        synchronized (xpCheckpointLock)
        {
            if ((!shutdown && xpCheckpointStopping) || configManager == null) return;
            final List<PendingXpMetricBatch> snapshot = new ArrayList<>();
            synchronized (this)
            {
                for (PendingXpMetricBatch batch : pendingXpMetricBatches.values()) snapshot.add(batch.copy());
            }
            writingPendingXpMetricBatches = true;
            try
            {
                configManager.setConfiguration("parentsguild", XP_BATCHES_CONFIG_KEY, gson.toJson(snapshot));
            }
            finally
            {
                writingPendingXpMetricBatches = false;
            }
        }
    }

    private static boolean isValidPendingXpMetricBatch(PendingXpMetricBatch batch)
    {
        return batch != null
            && cleanText(batch.eventId).matches("[A-Za-z0-9-]{8,64}")
            && !cleanText(batch.metricBatchKey).isEmpty()
            && !cleanText(batch.playerRsn).isEmpty()
            && !cleanText(batch.tileId).isEmpty()
            && !cleanText(batch.metricKey).isEmpty()
            && batch.gainedValue > 0L
            && batch.targetValue > 0L
            && !cleanText(batch.capturedAtUtc).isEmpty();
    }

    private static String xpMetricBatchKey(String playerRsn, String tileId, String metricKey, long targetValue)
    {
        return normalizeName(playerRsn) + "|" + cleanText(tileId) + "|" + cleanText(metricKey) + "|" + targetValue;
    }

    private String metricSessionIdFor(BingoBoardCell cell)
    {
        return metricLocalSessionIds.computeIfAbsent(metricProgressKey(cell), key -> UUID.randomUUID().toString());
    }

    private static String buildMetricSubmissionEventId()
    {
        return UUID.randomUUID().toString();
    }

    private void maybeRemindWomUpdateRequired(BingoBoardCell cell, long pluginProgress)
    {
        if (cell == null || pluginProgress < cell.getTargetValue())
        {
            return;
        }

        final String tileId = cleanText(cell.getTileId());
        if (tileId.isEmpty() || !metricWomUpdateReminderTileIds.add(tileId))
        {
            return;
        }

        sendGameMessage("ParentsGuild: \"" + cell.getLabel() + "\" appears complete locally. Log out and back in so Wise Old Man can update and confirm it.");
    }

    private List<BingoBoardCell> activeMetricTiles(String metricKey)
    {
        final List<BingoBoardCell> tiles = new ArrayList<>();
        final String cleanedMetricKey = cleanText(metricKey);
        final BingoBoardState board = bingoBoardState;
        if (cleanedMetricKey.isEmpty() || !board.isVisible())
        {
            return tiles;
        }

        for (List<BingoBoardCell> row : board.getGrid())
        {
            for (BingoBoardCell cell : row)
            {
                if (cell != null && cell.isActionable()
                    && "metric".equals(normalizeName(cell.getTileType()))
                    && cleanedMetricKey.equals(cleanText(cell.getMetricKey()))
                    && !cell.isCompleted())
                {
                    tiles.add(cell);
                }
            }
        }
        return tiles;
    }

    private void submitMetricClaim(String endpoint, String playerRsn, BingoBoardCell cell, long pluginProgress, long localGain, String sourceLabel)
    {
        if (endpoint.isEmpty() || !canSubmitToTile(cell, playerRsn))
        {
            return;
        }
        final String achievedAtUtc = CAPTURED_AT_FORMAT.format(Instant.now().truncatedTo(ChronoUnit.SECONDS));
        final String eventId = buildMetricSubmissionEventId();
        final JsonObject payload = new JsonObject();
        payload.addProperty("source", "runelite_plugin");
        payload.addProperty("eventId", eventId);
        final String metricSessionId = metricLocalSessionIds.get(metricProgressKey(cell));
        if (!cleanText(metricSessionId).isEmpty())
        {
            payload.addProperty("metricSessionId", metricSessionId);
        }
        payload.addProperty("playerRsn", playerRsn);
        payload.addProperty("tileId", cell.getTileId());
        addVisitId(payload, cell);
        payload.addProperty("metricKey", cell.getMetricKey());
        payload.addProperty("metricLabel", firstNonBlank(cell.getMetricLabel(), cell.getLabel(), sourceLabel));
        payload.addProperty("gainedValue", localGain);
        payload.addProperty("pluginProgressValue", pluginProgress);
        payload.addProperty("targetValue", cell.getTargetValue());
        payload.addProperty("achievedAtUtc", achievedAtUtc);

        final Request request = new Request.Builder()
            .url(endpoint)
            .header("Accept", "application/json")
            .post(RequestBody.create(JSON, gson.toJson(payload)))
            .build();

        okHttpClient.newCall(request).enqueue(new Callback()
        {
            @Override
            public void onFailure(Call call, IOException e)
            {
                log.warn("Bingo metric submission failed", e);
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException
            {
                try (Response httpResponse = response)
                {
                    final String responseBody = httpResponse.body() != null ? httpResponse.body().string() : "";
                    if (!httpResponse.isSuccessful())
                    {
                        log.warn("Bingo metric endpoint returned HTTP {}: {}", httpResponse.code(), responseBody);
                        return;
                    }

                    final JsonObject responseJson = parseResponseJson(responseBody);
                    final String outcome = jsonString(responseJson, "outcome");
                    if ("approved".equals(outcome))
                    {
                        sendGameMessage("ParentsGuild: WOM confirmed \"" + firstNonBlank(jsonString(responseJson, "tileLabel"), cell.getLabel()) + "\".");
                        requestBingoStatusRefresh(true);
                        requestBingoBoardRefresh(true);
                        return;
                    }
                    if ("submitted".equals(outcome))
                    {
                        requestBingoStatusRefresh(true);
                        requestBingoBoardRefresh(true);
                        return;
                    }
                    debugLog("Quiet bingo metric outcome={} tile={} response={}", outcome, cell.getLabel(), responseBody);
                }
            }
        });
    }

    @Subscribe
    public void onServerNpcLoot(ServerNpcLoot event)
    {
        final String npcName = cleanText(event.getComposition() != null ? event.getComposition().getName() : "");
        if ("death".equals(normalizeName(npcName)) || lastPickpocketLootTick == client.getTickCount())
        {
            return;
        }
        handleLoot(npcName, event.getItems());
    }

    @Subscribe
    public void onMenuOptionClicked(MenuOptionClicked event)
    {
        if (event == null)
        {
            return;
        }

        final String menuOption = cleanText(Text.removeTags(event.getMenuOption()));
        final String menuTarget = cleanText(Text.removeTags(event.getMenuTarget()));
        if (menuOption.toLowerCase(Locale.ROOT).startsWith("withdraw") && !menuTarget.isEmpty())
        {
            pendingStorageWithdrawalInteraction = new StorageWithdrawalInteraction(
                normalizeName(menuTarget),
                System.currentTimeMillis() + BANK_WITHDRAWAL_WINDOW_MILLIS
            );
        }

        final String normalizedMenuOption = normalizeName(menuOption);
        final String normalizedMenuTarget = normalizeName(menuTarget);
        final boolean stashInteraction = normalizedMenuTarget.contains("stash") || "uri".equals(normalizedMenuTarget);
        if (stashInteraction)
        {
            captureInventorySnapshot();
            clueStashInteractionExpiresAtMillis = System.currentTimeMillis() + NPC_INVENTORY_REWARD_WINDOW_MILLIS;
        }
        final boolean recoveryInteraction = isDirectRecoveryInteraction(normalizedMenuOption, normalizedMenuTarget)
            || (recoveryInterfaceOpen && isRecoveryCollectionOption(normalizedMenuOption));
        if (recoveryInteraction)
        {
            captureInventorySnapshot();
            pendingRecoveryInteraction = new RecoveryInteraction(
                menuTarget,
                System.currentTimeMillis() + RECOVERY_INTERACTION_WINDOW_MILLIS
            );
        }

        final boolean npcRewardInteraction = "Talk-to".equalsIgnoreCase(menuOption) && !menuTarget.isEmpty();
        final boolean lootChestInteraction = "Open".equalsIgnoreCase(menuOption)
            && INVENTORY_LOOT_CHEST_NAMES.contains(normalizeName(menuTarget));
        if (!recoveryInteraction && !stashInteraction && (npcRewardInteraction || lootChestInteraction))
        {
            captureInventorySnapshot();
            pendingNpcInventoryRewardInteraction = new NpcInventoryRewardInteraction(
                menuTarget,
                System.currentTimeMillis() + NPC_INVENTORY_REWARD_WINDOW_MILLIS
            );
        }
    }

    @Subscribe
    public void onWidgetLoaded(WidgetLoaded event)
    {
        final int groupId = event.getGroupId();
        if (RECOVERY_INTERFACE_IDS.contains(groupId))
        {
            recoveryInterfaceOpen = true;
            pendingRecoveryInteraction = null;
            captureInventorySnapshot();
        }

        if (STORAGE_INTERFACE_IDS.contains(groupId))
        {
            storageInterfaceOpen = true;
            captureInventorySnapshot();
        }
    }

    @Subscribe
    public void onWidgetClosed(WidgetClosed event)
    {
        if (RECOVERY_INTERFACE_IDS.contains(event.getGroupId()))
        {
            recoveryInterfaceOpen = false;
        }
        if (STORAGE_INTERFACE_IDS.contains(event.getGroupId()))
        {
            storageInterfaceOpen = false;
        }
    }

    @Subscribe
    public void onItemContainerChanged(ItemContainerChanged event)
    {
        final int containerId = event.getContainerId();
        if (containerId == net.runelite.api.InventoryID.INVENTORY.getId())
        {
            handleNpcInventoryReward(event.getItemContainer());
            return;
        }
        if (!BINGO_REWARD_CONTAINER_IDS.contains(containerId))
        {
            return;
        }

        handleRewardContainer(containerId, event.getItemContainer());
    }

    // Login sync

    private void requestLoginInitialSync()
    {
        verifiedAttendancePairingId = "";
        unreadPluginNotifications = 0;
        verifySavedAttendancePairing();
        requestLoginSyncAttempt();
    }

    private void requestLoginSyncAttempt()
    {
        final String playerName = currentLocalPlayerName();
        if (playerName.isEmpty())
        {
            debugLog("Skipping login sync attempt because local player name is not available yet.");
            schedulePluginSyncAfter(5L);
            return;
        }
        setGameAccount(playerName);
        pushPanelState();
        if (pluginSyncMode != PluginSyncMode.LEGACY)
        {
            requestPluginSync(true);
            return;
        }
        requestWomRefresh(true);
        requestBingoStatusRefresh(true);
        requestBingoBoardRefresh(true);
    }

    private void startLegacyPolling()
    {
        if (pluginSyncTask != null)
        {
            pluginSyncTask.cancel(false);
            pluginSyncTask = null;
        }
        rescheduleWomRefresh();
        rescheduleBingoStatusRefresh();
        rescheduleBingoBoardRefresh();
        requestBingoBoardRefresh(false);
        rescheduleLocationHeartbeat();
        rescheduleLocationSettingsRefresh();
        rescheduleClanChatRelay();
        requestPluginLocationSettings();
    }

    private void schedulePluginSyncAfter(long delaySeconds)
    {
        if (pluginSyncMode == PluginSyncMode.LEGACY || womExecutor == null)
        {
            return;
        }
        if (pluginSyncTask != null)
        {
            pluginSyncTask.cancel(false);
            pluginSyncTask = null;
        }
        final long boundedSeconds = Math.max(1L, Math.min(PLUGIN_SYNC_IDLE_SECONDS, delaySeconds));
        pluginSyncTask = womExecutor.schedule(() -> requestPluginSync(false), boundedSeconds, TimeUnit.SECONDS);
    }

    private void requestPluginSync(boolean manual)
    {
        if (pluginSyncMode == PluginSyncMode.LEGACY)
        {
            return;
        }
        if (womExecutor == null || resolvePluginSyncEndpoint().isEmpty())
        {
            return;
        }
        if (!pluginSyncInFlight.compareAndSet(false, true))
        {
            if (manual) gameSyncAfterFlight.set(true);
            return;
        }

        clientThread.invoke(() -> {
            final String playerRsn = currentLocalPlayerName();
            if (client.getGameState() != GameState.LOGGED_IN || playerRsn.isEmpty() || womExecutor == null)
            {
                pluginSyncInFlight.set(false);
                schedulePluginSyncAfter(PLUGIN_SYNC_IDLE_SECONDS);
                return;
            }

            setGameAccount(playerRsn);
            final long generation = gameAccountGeneration;
            final JsonObject requestPayload = buildPluginSyncRequest(playerRsn);
            womExecutor.execute(() -> performPluginSync(resolvePluginSyncEndpoint(), requestPayload, manual, generation));
        });
    }

    private JsonObject buildPluginSyncRequest(String playerRsn)
    {
        final JsonObject payload = new JsonObject();
        payload.addProperty("protocolVersion", PLUGIN_SYNC_PROTOCOL_VERSION);
        final JsonArray gameTypes = new JsonArray();
        gameTypes.add("bingo");
        gameTypes.add("chutes_ladders");
        final JsonObject capabilities = new JsonObject();
        capabilities.add("gameTypes", gameTypes);
        payload.add("capabilities", capabilities);
        payload.addProperty("playerRsn", playerRsn);
        payload.addProperty("panelRevision", normalizeName(playerRsn).equals(clanPanelRevisionOwner) ? clanPanelRevision : "");
        payload.addProperty("bingoRevision", bingoBoardRevision);
        payload.addProperty("bingoNotificationRevision", bingoNotificationRevision);
        payload.addProperty("settingsRevision", pluginSyncSettingsRevision);
        payload.addProperty("chatCursor", clanChatRelayCursor);
        payload.addProperty("chatCursorInitialized", clanChatRelayCursorInitialized);
        if (attendancePairingRequestId.isEmpty() && !attendancePairingId().isEmpty() && !attendancePairingSecret().isEmpty())
        {
            final JsonObject authorization = new JsonObject();
            authorization.addProperty("requestId", attendancePairingId());
            authorization.addProperty("pairingSecret", attendancePairingSecret());
            payload.add("pluginAuthorization", authorization);
        }

        final boolean configuredClanChatActive = isConfiguredClanChatChannel(ChatMessageType.CLAN_CHAT);
        // The first sync learns the configured clan name. It never requests a
        // relay lease until the local channel has been verified against it.
        final boolean chatEnabled = configuredClanChatActive
            || (clanChatRelayClanName.isEmpty() && client.getClanChannel() != null);
        final long now = System.currentTimeMillis();
        final boolean relayCheck = configuredClanChatActive
            && now - lastClanChatRelayOutgoingCheckAtMillis >= TimeUnit.SECONDS.toMillis(clanChatRelayOutgoingCheckSeconds);
        final JsonObject features = new JsonObject();
        features.addProperty("panel", true);
        features.addProperty("pluginInbox", true);
        features.addProperty("bingo", true);
        // Drop eligibility is derived from this cached board so drop captures do
        // not need a second request immediately after a loot event.
        features.addProperty("bingoBoard", true);
        features.addProperty("liveGameBoard", liveGameBoardSync());
        features.addProperty("chat", chatEnabled);
        payload.add("features", features);
        payload.addProperty("relayCheck", relayCheck);
        payload.addProperty("outgoingEligible", relayCheck && configuredClanChatActive);

        final JsonObject location = buildDueLocationHeartbeatPayload(playerRsn, now);
        if (location != null)
        {
            payload.add("location", location);
        }

        final JsonArray metricBatches = dueXpMetricBatches(playerRsn, now);
        if (metricBatches.size() > 0)
        {
            payload.add("metricBatches", metricBatches);
        }
        return payload;
    }

    private void performPluginSync(String endpoint, JsonObject requestPayload, boolean manual, long generation)
    {
        final Request request = new Request.Builder()
            .url(endpoint)
            .header("Accept", "application/json")
            .post(RequestBody.create(JSON, gson.toJson(requestPayload)))
            .build();
        enqueueWebsiteRequest(request, (code, responseBody) -> {
            if (generation != gameAccountGeneration) { pluginSyncInFlight.set(false); schedulePluginSyncAfter(1); return; }
            try
            {
                if (code == 404 || code == 405)
                {
                    pluginSyncMode = PluginSyncMode.LEGACY;
                    startLegacyPolling();
                    requestWomRefresh(true);
                    return;
                }
                if (code < 200 || code >= 300)
                {
                    if (code == 401 || code == 403)
                    {
                        recordBoardSyncError();
                        pluginSyncFailureCount = 0;
                        schedulePluginSyncAfter(PLUGIN_SYNC_IDLE_SECONDS);
                        return;
                    }
                    throw new IllegalStateException("HTTP " + code + " for plugin sync: " + responseBody);
                }

                final JsonObject payload = parseResponseJson(responseBody);
                if (payload.entrySet().isEmpty() || (payload.has("ok") && !jsonBoolean(payload, "ok")))
                {
                    throw new IllegalStateException("Invalid plugin sync response");
                }
                if (jsonInt(payload, "protocolVersion") < PLUGIN_SYNC_PROTOCOL_VERSION)
                {
                    pluginSyncMode = PluginSyncMode.LEGACY;
                    startLegacyPolling();
                    requestWomRefresh(true);
                    return;
                }

                pluginSyncMode = PluginSyncMode.UNIFIED;
                pluginSyncFailureCount = 0;
                applyUnifiedPluginSyncPayload(payload, jsonString(requestPayload, "playerRsn"), generation);
                final int nextSyncSeconds = liveGameBoardSync() ? 5
                    : Math.max(PLUGIN_SYNC_ACTIVE_SECONDS, Math.min(PLUGIN_SYNC_IDLE_SECONDS, jsonInt(payload, "nextSyncSeconds")));
                schedulePluginSyncAfter(nextSyncSeconds > 0 ? nextSyncSeconds : PLUGIN_SYNC_PANEL_SECONDS);
            }
            finally {
                pluginSyncInFlight.set(false);
                if (gameSyncAfterFlight.getAndSet(false)) schedulePluginSyncAfter(1);
            }
        }, ex -> {
            if (generation != gameAccountGeneration) { pluginSyncInFlight.set(false); schedulePluginSyncAfter(1); return; }
            pluginSyncFailureCount++;
            recordBoardSyncError();
            final long retryMillis = Math.min(
                PLUGIN_SYNC_RETRY_MAX_MILLIS,
                TimeUnit.SECONDS.toMillis(15L * (1L << Math.min(4, Math.max(0, pluginSyncFailureCount - 1))))
            );
            if (config.debug() || manual)
            {
                log.warn("ParentsGuild unified sync failed", ex);
            }
            schedulePluginSyncAfter(Math.max(1L, TimeUnit.MILLISECONDS.toSeconds(retryMillis)));
            pluginSyncInFlight.set(false);
            if (gameSyncAfterFlight.getAndSet(false)) schedulePluginSyncAfter(1);
        });
    }

    private synchronized void applyUnifiedPluginSyncPayload(JsonObject payload, String playerRsn, long generation)
    {
        if (generation != gameAccountGeneration || !isGameAccount(playerRsn))
        {
            return;
        }
        if (payload.has("pluginAuthorization") && attendancePairingRequestId.isEmpty()
            && normalizeName(playerRsn).equals(normalizeName(attendanceSubmitterRsn())))
        {
            final JsonObject authorization = jsonObject(payload, "pluginAuthorization");
            final String pairingId = jsonString(authorization, "requestId");
            if (pairingId.equals(attendancePairingId()))
            {
                final boolean approved = "approved".equals(jsonString(authorization, "status"));
                verifiedAttendancePairingId = approved ? pairingId : "";
                attendancePairingStatus = approved ? "Connected" : "Authorization revoked. Reconnect Discord.";
                if (!approved) unreadPluginNotifications = 0;
                else if (jsonBoolean(jsonObject(payload, "pluginInbox"), "available"))
                {
                    unreadPluginNotifications = Math.max(0, jsonInt(jsonObject(payload, "pluginInbox"), "unreadCount"));
                }
            }
        }
        applyUnifiedPluginSyncSettings(jsonObject(payload, "settings"));
        if (payload.has("panel"))
        {
            applyUnifiedClanPanelPayload(jsonObject(payload, "panel"), playerRsn);
        }

        if (payload.has("bingo") && payload.get("bingo").isJsonObject())
        {
            final JsonObject board = payload.getAsJsonObject("bingo").deepCopy();
            for (String key : new String[]{"gameType", "chutesLadders", "overlayTasks"})
            {
                if (!board.has(key) && payload.has(key))
                {
                    board.add(key, payload.get(key));
                }
            }
            final BingoBoardState nextBoardState = parseBingoBoardPayload(
                board,
                playerRsn,
                resolveBingoBoardEndpoint()
            );
            applyBingoBoardState(nextBoardState);
            recordBoardSync(board);
        }
        else if (payload.has("active") && payload.has("matched"))
        {
            applyBingoBoardState(parseBingoBoardPayload(payload, playerRsn, resolveBingoBoardEndpoint()));
            recordBoardSync(payload);
        }

        if (payload.has("chat") && payload.get("chat").isJsonObject())
        {
            applyUnifiedClanChatPayload(payload.getAsJsonObject("chat"));
        }
        if (payload.has("location") && payload.get("location").isJsonObject()
            && "updated".equals(jsonString(payload.getAsJsonObject("location"), "outcome")))
        {
            lastLocationHeartbeatAtMillis = System.currentTimeMillis();
        }
        applyXpMetricBatchResults(jsonArray(payload, "metricResults"));

        for (CompetitionView competitionView : womPanelState.getCompetitions())
        {
            maybeWarnCompetitionEndingSoon(competitionView, Instant.now());
        }
        pushPanelState();
    }

    private void applyUnifiedPluginSyncSettings(JsonObject settings)
    {
        final String revision = cleanText(jsonString(settings, "revision"));
        if (revision.matches("[a-f0-9]{40}"))
        {
            pluginSyncSettingsRevision = revision;
        }
        if (jsonBoolean(settings, "unchanged"))
        {
            return;
        }

        final int configuredLocationInterval = jsonInt(settings, "locationHeartbeatSeconds");
        if (configuredLocationInterval > 0)
        {
            locationHeartbeatIntervalSeconds = Math.max(60, Math.min(900, configuredLocationInterval));
        }
        final int configuredPanelInterval = jsonInt(settings, "panelRefreshSeconds");
        if (configuredPanelInterval > 0)
        {
            clanPanelRefreshSeconds = Math.max(30, Math.min(3600, configuredPanelInterval));
        }
    }

    private void applyUnifiedClanPanelPayload(JsonObject payload, String playerRsn)
    {
        final String normalizedRsn = normalizeName(playerRsn);
        final String revision = firstNonBlank(jsonString(payload, "revision"), jsonString(payload, "panelRevision"));
        if (revision.matches("[a-f0-9]{40}"))
        {
            clanPanelRevision = revision;
            clanPanelRevisionOwner = normalizedRsn;
        }
        if (jsonBoolean(payload, "unchanged"))
        {
            bingoMembershipResolved = true;
            return;
        }
        if (!jsonBoolean(payload, "matched"))
        {
            attendanceRosterNames = Collections.emptyMap();
            womPanelState = WomPanelState.message("Clan panel unavailable.", "This account is not on the active ParentsGuild roster.");
            bingoMembershipResolved = true;
            return;
        }

        applyClanPanelRefreshInterval(payload);
        updateAttendanceRoster(jsonArray(payload, "attendanceRoster"));
        final ClanProfileState profile = parseClanProfileState(jsonObject(payload, "profile"), playerRsn);
        final BingoPanelState bingo = parseBingoPanelState(jsonObject(payload, "bingo"));
        final WomEventsPayload womEvents = parseWomEventsPayload(jsonObject(payload, "womEvents"));
        final AnnouncementState announcement = parseAnnouncementState(jsonObject(payload, "announcements"));
        final QuickLinksState quickLinks = parseQuickLinksState(jsonObject(payload, "quickLinks"));
        final List<UpcomingEventState> upcomingEvents = parseUpcomingEvents(jsonArray(payload, "upcomingEvents"));
        final List<CompetitionView> competitions = womEvents.getCompetitions();
        final String statusMessage = competitions.isEmpty()
            ? "No active WOM events."
            : competitions.size() + " active WOM event" + (competitions.size() == 1 ? "" : "s") + ".";
        final String detail = womEvents.getDetailMessage().isEmpty()
            ? "Last updated " + formatDisplayDateTime(Instant.now())
            : womEvents.getDetailMessage();

        womPanelState = new WomPanelState(false, statusMessage, detail, profile, bingo, announcement, quickLinks, upcomingEvents, competitions);
        bingoMembershipResolved = true;
    }

    private void applyUnifiedClanChatPayload(JsonObject payload)
    {
        final long now = System.currentTimeMillis();
        clanChatRelayClanName = normalizeName(jsonString(payload, "clanName"));
        if (payload.has("outgoingRelayCheckSeconds"))
        {
            clanChatRelayOutgoingCheckSeconds = Math.max(30, Math.min(300, jsonInt(payload, "outgoingRelayCheckSeconds")));
        }
        if (payload.has("outgoingRelayActive"))
        {
            lastClanChatRelayOutgoingCheckAtMillis = now;
            clanChatRelayOutgoingActive = jsonBoolean(payload, "outgoingRelayActive");
        }

        if (!jsonBoolean(payload, "enabled"))
        {
            clanChatRelayCursorInitialized = false;
            clanChatRelayOutgoingActive = false;
            return;
        }

        final long nextCursor = Math.max(clanChatRelayCursor, jsonLong(payload, "cursor"));
        if (!clanChatRelayCursorInitialized)
        {
            clanChatRelayCursor = nextCursor;
            clanChatRelayCursorInitialized = true;
            return;
        }

        for (JsonElement element : jsonArray(payload, "messages"))
        {
            if (!element.isJsonObject())
            {
                continue;
            }
            final JsonObject message = element.getAsJsonObject();
            final String senderName = cleanText(jsonString(message, "senderName"));
            final String rankName = cleanText(jsonString(message, "rankName"));
            final String text = cleanText(jsonString(message, "message"));
            if (!senderName.isEmpty() && !text.isEmpty())
            {
                displayDiscordClanChatMessage(senderName, rankName, text);
            }
        }
        clanChatRelayCursor = nextCursor;
    }

    private boolean queueBingoActionBoardPatch(JsonObject response, String playerRsn)
    {
        if (bingoBoardState.isChutesLadders())
        {
            return false; // Only polling selects the current visit; an action response may arrive late.
        }
        if (response == null || !response.has("board") || !response.get("board").isJsonObject())
        {
            return false;
        }

        if (womExecutor == null)
        {
            return false;
        }
        final JsonObject boardPatch = parseResponseJson(response.get("board").toString());
        womExecutor.execute(() -> applyBingoActionBoardPatch(boardPatch, playerRsn));
        return true;
    }

    private synchronized void applyBingoActionBoardPatch(JsonObject boardPatch, String playerRsn)
    {
        if (!isGameAccount(playerRsn) || bingoBoardState.isChutesLadders())
        {
            return;
        }
        final BingoBoardState nextBoardState = parseBingoBoardPayload(
            boardPatch,
            playerRsn,
            resolveBingoBoardEndpoint()
        );
        applyBingoBoardState(nextBoardState);
        pushPanelState();
    }

    // WOM and clan panel refresh

    void requestWomRefresh(boolean manual)
    {
        if (pluginSyncMode != PluginSyncMode.LEGACY)
        {
            requestPluginSync(manual);
            return;
        }
        if (womExecutor == null)
        {
            return;
        }

        if (!config.enableWomEventTracking())
        {
            womPanelState = WomPanelState.message("WOM event tracking is disabled.", "Enable it in the plugin config to load active competitions.");
            pushPanelState();
            return;
        }

        final String websiteBase = resolveEndpointBase(config.websiteBaseUrl());
        if (websiteBase.isEmpty())
        {
            womPanelState = WomPanelState.message("Set the website base URL.", "The plugin loads the WOM group ID from the ParentsGuild website.");
            pushPanelState();
            return;
        }

        if (!womRefreshInFlight.compareAndSet(false, true))
        {
            debugLog("Skipped WOM refresh because another refresh is already running.");
            return;
        }

        final WomPanelState currentState = womPanelState;
        womPanelState = currentState.withLoading(true, "Refreshing WOM events...");
        pushPanelState();
        final String playerRsn = cleanText(lastLoggedInRsn);
        womExecutor.execute(() -> refreshWomState(playerRsn, manual, currentState));
    }

    private void rescheduleWomRefresh()
    {
        if (pluginSyncMode != PluginSyncMode.LEGACY)
        {
            return;
        }
        if (womRefreshTask != null)
        {
            womRefreshTask.cancel(false);
            womRefreshTask = null;
        }

        if (womExecutor == null || !config.enableWomEventTracking() || resolveEndpointBase(config.websiteBaseUrl()).isEmpty())
        {
            return;
        }

        final int intervalSeconds = clanPanelRefreshSeconds > 0
            ? Math.max(30, Math.min(3600, clanPanelRefreshSeconds))
            : Math.max(30, config.womRefreshSeconds());
        womRefreshTask = womExecutor.scheduleWithFixedDelay(
            () -> requestWomRefresh(false),
            intervalSeconds,
            intervalSeconds,
            TimeUnit.SECONDS
        );
    }

    private void refreshWomState(String playerRsn, boolean manual, WomPanelState previousState)
    {
        final long startedAtMillis = System.currentTimeMillis();
        try
        {
            womPanelState = fetchClanPanelState(playerRsn, previousState);
            bingoMembershipResolved = true;
            for (CompetitionView competitionView : womPanelState.getCompetitions())
            {
                maybeWarnCompetitionEndingSoon(competitionView, Instant.now());
            }

            pushPanelState();
            if (manual && config.debug())
            {
                log.debug("[ParentsGuild] clan panel refresh loaded {} active competitions in {}ms", womPanelState.getCompetitions().size(), System.currentTimeMillis() - startedAtMillis);
            }
        }
        catch (Exception ex)
        {
            log.warn("Failed to refresh ParentsGuild clan panel data", ex);
            final String detail = manual ? "Refresh failed. Check the website URL and roster RSN." : "Will retry automatically.";
            womPanelState = womPanelState.withFailure("Failed to load clan panel.", detail);
            pushPanelState();
            if (config.debug() || (System.currentTimeMillis() - startedAtMillis) > WOM_HTTP_TIMEOUT_WARNING_MILLIS)
            {
                log.debug("[ParentsGuild] clan panel refresh failed after {}ms", System.currentTimeMillis() - startedAtMillis);
            }
        }
        finally
        {
            womRefreshInFlight.set(false);
        }
    }

    private void maybeWarnCompetitionEndingSoon(CompetitionView competition, Instant now)
    {
        final long minutesRemaining = Duration.between(now, competition.getEndsAt()).toMinutes();
        if (minutesRemaining < 0 || minutesRemaining > Math.max(1, config.womWarningMinutesBeforeEnd()))
        {
            return;
        }

        final long marker = competition.getEndsAt().getEpochSecond();
        final Long existingMarker = womWarningMarkers.putIfAbsent(competition.getId(), marker);
        if (Objects.equals(existingMarker, marker))
        {
            return;
        }

        notifier.notify("ParentsGuild: refresh WOM hiscores, \"" + competition.getTitle() + "\" ends in " + Math.max(1, minutesRemaining) + " minute(s).");
    }

    // Player-controlled location heartbeat

    private void requestPluginLocationSettings()
    {
        if (pluginSyncMode != PluginSyncMode.LEGACY)
        {
            requestPluginSync(false);
            return;
        }
        final ScheduledExecutorService executor = womExecutor;
        final String endpoint = resolvePluginLocationSettingsEndpoint();
        if (executor == null || endpoint.isEmpty() || !config.enableLocationHeartbeat())
        {
            return;
        }

        executor.execute(() -> {
            try
            {
                locationHeartbeatIntervalSeconds = fetchLocationHeartbeatIntervalSeconds(endpoint);
                rescheduleLocationHeartbeat();
            }
            catch (IOException | RuntimeException ex)
            {
                debugLog("Could not load plugin location timing: {}", ex.getMessage());
            }
        });
    }

    private void rescheduleLocationSettingsRefresh()
    {
        if (locationSettingsTask != null)
        {
            locationSettingsTask.cancel(false);
            locationSettingsTask = null;
        }

        if (pluginSyncMode != PluginSyncMode.LEGACY)
        {
            return;
        }

        if (womExecutor == null || !config.enableLocationHeartbeat() || resolveEndpointBase(config.websiteBaseUrl()).isEmpty())
        {
            return;
        }

        locationSettingsTask = womExecutor.scheduleWithFixedDelay(
            this::requestPluginLocationSettings,
            LOCATION_SETTINGS_REFRESH_MILLIS,
            LOCATION_SETTINGS_REFRESH_MILLIS,
            TimeUnit.MILLISECONDS
        );
    }

    private void rescheduleLocationHeartbeat()
    {
        if (locationHeartbeatTask != null)
        {
            locationHeartbeatTask.cancel(false);
            locationHeartbeatTask = null;
        }

        if (pluginSyncMode != PluginSyncMode.LEGACY)
        {
            return;
        }

        if (womExecutor == null || !config.enableLocationHeartbeat() || resolveEndpointBase(config.websiteBaseUrl()).isEmpty())
        {
            return;
        }

        locationHeartbeatTask = womExecutor.scheduleWithFixedDelay(
            this::requestLocationHeartbeat,
            locationHeartbeatIntervalSeconds,
            locationHeartbeatIntervalSeconds,
            TimeUnit.SECONDS
        );
    }

    private void requestLocationHeartbeat()
    {
        if (pluginSyncMode != PluginSyncMode.LEGACY)
        {
            requestPluginSync(false);
            return;
        }
        final ScheduledExecutorService executor = womExecutor;
        final String endpoint = resolvePluginLocationHeartbeatEndpoint();
        if (executor == null || endpoint.isEmpty() || !config.enableLocationHeartbeat()
            || client.getGameState() != GameState.LOGGED_IN || !locationHeartbeatInFlight.compareAndSet(false, true))
        {
            return;
        }

        clientThread.invoke(() -> {
            try
            {
                final Player localPlayer = client.getLocalPlayer();
                final String playerRsn = currentLocalPlayerName();
                final boolean isOnBoat = localPlayer != null && localPlayer.getWorldView().getId() != WorldView.TOPLEVEL;
                WorldPoint location = localPlayer == null
                    ? null
                    : WorldPoint.fromLocalInstance(client, localPlayer.getLocalLocation());
                if (isOnBoat)
                {
                    final WorldEntity boat = client.getTopLevelWorldView()
                        .worldEntities()
                        .byIndex(localPlayer.getWorldView().getId());
                    if (boat != null)
                    {
                        location = WorldPoint.fromLocalInstance(client, boat.getLocalLocation());
                    }
                }
                final long now = System.currentTimeMillis();
                if (!canShareLocationHeartbeat()
                    || client.getVarbitValue(VarbitID.INSIDE_WILDERNESS) > 0
                    || location == null || playerRsn.isEmpty()
                    || now - lastLocationHeartbeatAtMillis < LOCATION_HEARTBEAT_MIN_GAP_MILLIS)
                {
                    return;
                }

                lastLocationHeartbeatAtMillis = now;
                final JsonObject payload = new JsonObject();
                payload.addProperty("playerRsn", playerRsn);
                payload.addProperty("worldId", client.getWorld());
                payload.addProperty("worldX", location.getX());
                payload.addProperty("worldY", location.getY());
                payload.addProperty("plane", location.getPlane());
                payload.addProperty("isOnBoat", isOnBoat);
                executor.execute(() -> submitLocationHeartbeat(endpoint, payload));
            }
            finally
            {
                locationHeartbeatInFlight.set(false);
            }
        });
    }

    private boolean canShareLocationHeartbeat()
    {
        return client.getClanChannel() != null
            && client.getVarpValue(VarPlayerID.OPTION_PM) != 2;
    }

    private JsonObject buildDueLocationHeartbeatPayload(String playerRsn, long now)
    {
        if (!config.enableLocationHeartbeat()
            || now - lastLocationHeartbeatAtMillis < TimeUnit.SECONDS.toMillis(locationHeartbeatIntervalSeconds)
            || !canShareLocationHeartbeat()
            || client.getVarbitValue(VarbitID.INSIDE_WILDERNESS) > 0)
        {
            return null;
        }

        final Player localPlayer = client.getLocalPlayer();
        final boolean isOnBoat = localPlayer != null && localPlayer.getWorldView().getId() != WorldView.TOPLEVEL;
        WorldPoint location = localPlayer == null
            ? null
            : WorldPoint.fromLocalInstance(client, localPlayer.getLocalLocation());
        if (isOnBoat)
        {
            final WorldEntity boat = client.getTopLevelWorldView().worldEntities().byIndex(localPlayer.getWorldView().getId());
            if (boat != null)
            {
                location = WorldPoint.fromLocalInstance(client, boat.getLocalLocation());
            }
        }
        if (location == null || playerRsn.isEmpty())
        {
            return null;
        }

        final JsonObject payload = new JsonObject();
        payload.addProperty("worldId", client.getWorld());
        payload.addProperty("worldX", location.getX());
        payload.addProperty("worldY", location.getY());
        payload.addProperty("plane", location.getPlane());
        payload.addProperty("isOnBoat", isOnBoat);
        return payload;
    }

    private void submitLocationHeartbeat(String endpoint, JsonObject payload)
    {
        final Request request = new Request.Builder()
            .url(endpoint)
            .header("Accept", "application/json")
            .post(RequestBody.create(JSON, gson.toJson(payload)))
            .build();
        try (Response response = okHttpClient.newCall(request).execute())
        {
            if (!response.isSuccessful())
            {
                debugLog("Location heartbeat returned HTTP {}", response.code());
            }
        }
        catch (IOException | RuntimeException ex)
        {
            debugLog("Location heartbeat failed: {}", ex.getMessage());
        }
    }

    private int fetchLocationHeartbeatIntervalSeconds(String endpoint) throws IOException
    {
        final int configuredInterval = jsonInt(getJsonObject(endpoint), "locationHeartbeatSeconds");
        return configuredInterval > 0
            ? Math.max(60, Math.min(900, configuredInterval))
            : LOCATION_HEARTBEAT_INTERVAL_SECONDS;
    }

    // Clan chat relay

    private void rescheduleClanChatRelay()
    {
        if (pluginSyncMode != PluginSyncMode.LEGACY)
        {
            if (clanChatRelayTask != null)
            {
                clanChatRelayTask.cancel(false);
                clanChatRelayTask = null;
            }
            return;
        }
        scheduleClanChatRelay(CLAN_CHAT_RELAY_POLL_SECONDS, true);
    }

    private void scheduleClanChatRelay(int pollSeconds, boolean resetCursor)
    {
        if (clanChatRelayTask != null)
        {
            clanChatRelayTask.cancel(false);
            clanChatRelayTask = null;
        }
        clanChatRelayPollSeconds = Math.max(5, Math.min(300, pollSeconds));
        if (resetCursor)
        {
            clanChatRelayCursor = 0L;
            clanChatRelayCursorInitialized = false;
            clanChatRelayClanName = "";
            lastClanChatRelayOutgoingCheckAtMillis = 0L;
            clanChatRelayOutgoingActive = false;
        }

        if (clanChatRelayExecutor == null || resolveClanChatRelayEndpoint().isEmpty())
        {
            return;
        }

        clanChatRelayTask = clanChatRelayExecutor.scheduleWithFixedDelay(
            this::requestClanChatRelayMessages,
            1,
            clanChatRelayPollSeconds,
            TimeUnit.SECONDS
        );
    }

    private void requestClanChatRelayMessages()
    {
        if (pluginSyncMode != PluginSyncMode.LEGACY)
        {
            return;
        }
        if (!clanChatRelayPollInFlight.compareAndSet(false, true))
        {
            return;
        }

        try
        {
            final String playerRsn = currentLocalPlayerName();
            final String endpoint = resolveClanChatRelayEndpoint();
            if (playerRsn.isEmpty() || endpoint.isEmpty() || client.getGameState() != GameState.LOGGED_IN)
            {
                clanChatRelayOutgoingActive = false;
                return;
            }

            final long now = System.currentTimeMillis();
            final boolean relayClanNameKnown = !clanChatRelayClanName.isEmpty();
            final boolean checkOutgoingRelay = !relayClanNameKnown || now - lastClanChatRelayOutgoingCheckAtMillis >= TimeUnit.SECONDS.toMillis(clanChatRelayOutgoingCheckSeconds);
            final boolean outgoingEligible = checkOutgoingRelay && isConfiguredClanChatChannel(ChatMessageType.CLAN_CHAT);
            final String url = endpoint
                + "?playerRsn=" + URLEncoder.encode(playerRsn, StandardCharsets.UTF_8.toString())
                + "&after=" + clanChatRelayCursor
                + (clanChatRelayCursorInitialized ? "" : "&skipExisting=1")
                + (checkOutgoingRelay ? "&relayCheck=1&outgoingEligible=" + (outgoingEligible ? "1" : "0") : "");
            final JsonObject payload = getJsonObject(url);
            clanChatRelayClanName = normalizeName(jsonString(payload, "clanName"));
            if (payload.has("outgoingRelayCheckSeconds"))
            {
                clanChatRelayOutgoingCheckSeconds = Math.max(30, Math.min(300, jsonInt(payload, "outgoingRelayCheckSeconds")));
            }
            if (checkOutgoingRelay)
            {
                lastClanChatRelayOutgoingCheckAtMillis = relayClanNameKnown ? now : 0L;
                clanChatRelayOutgoingActive = jsonBoolean(payload, "outgoingRelayActive");
            }
            if (payload.has("pollIntervalSeconds"))
            {
                final int configuredPollSeconds = Math.max(5, Math.min(300, jsonInt(payload, "pollIntervalSeconds")));
                if (configuredPollSeconds != clanChatRelayPollSeconds)
                {
                    scheduleClanChatRelay(configuredPollSeconds, false);
                }
            }
            if (!jsonBoolean(payload, "enabled"))
            {
                clanChatRelayCursorInitialized = false;
                clanChatRelayOutgoingActive = false;
                return;
            }

            final long nextCursor = Math.max(clanChatRelayCursor, jsonLong(payload, "cursor"));
            if (!clanChatRelayCursorInitialized)
            {
                clanChatRelayCursor = nextCursor;
                clanChatRelayCursorInitialized = true;
                return;
            }

            for (JsonElement element : jsonArray(payload, "messages"))
            {
                if (!element.isJsonObject())
                {
                    continue;
                }
                final JsonObject message = element.getAsJsonObject();
                final String senderName = cleanText(jsonString(message, "senderName"));
                final String rankName = cleanText(jsonString(message, "rankName"));
                final String text = cleanText(jsonString(message, "message"));
                if (senderName.isEmpty() || text.isEmpty())
                {
                    continue;
                }
                displayDiscordClanChatMessage(senderName, rankName, text);
            }
            clanChatRelayCursor = nextCursor;
        }
        catch (Exception ex)
        {
            if (config.debug())
            {
                log.debug("Clan chat relay poll failed", ex);
            }
        }
        finally
        {
            clanChatRelayPollInFlight.set(false);
        }
    }

    private void displayDiscordClanChatMessage(String senderName, String rankName, String message)
    {
        final ScheduledExecutorService executor = clanChatRelayExecutor;
        final long generation = gameAccountGeneration;
        if (executor == null || executor.isShutdown()) return;
        try {
            executor.execute(() -> {
                if (generation != gameAccountGeneration || clanChatRelayExecutor != executor) return;
                // Unified sync owns the plugin monitor; do not download icons on that path.
                final BufferedImage rankIcon = rankName.isEmpty() ? null : loadRemoteImage(resolveClanRankIconEndpoint(rankName));
                clientThread.invoke(() -> {
                    if (generation != gameAccountGeneration || clanChatRelayExecutor != executor) return;
                    rememberInjectedDiscordMessage(senderName, message);
                    rememberInjectedDiscordMessage("[ParentsGuild] " + senderName, message);
                    final String rankTag = registerClanChatRankIcon(rankName, rankIcon);
                    final String discordTag = registerDiscordChatIcon();
                    client.addChatMessage(
                        ChatMessageType.CLAN_MESSAGE,
                        "",
                        rankTag + discordTag + " <col=" + colorHex(config.discordChatTextColor()) + ">" + senderName + ": " + message + "</col>",
                        "ParentsGuild",
                        false
                    );
                });
            });
        } catch (RejectedExecutionException ignored) {
            // The plugin stopped after the executor was captured.
        }
    }

    private String registerClanChatRankIcon(String rankName, BufferedImage image)
    {
        if (rankName.isEmpty() || image == null)
        {
            return "";
        }

        final int iconId = clanChatRankIconIds.computeIfAbsent(normalizeName(rankName), ignored -> {
            final int reservedIconId = chatIconManager.reserveChatIcon();
            chatIconManager.updateChatIcon(reservedIconId, ImageUtil.outlineImage(image, new Color(33, 33, 33)));
            return reservedIconId;
        });
        return chatIconTag(iconId);
    }

    private String registerDiscordChatIcon()
    {
        if (discordChatIconId < 0)
        {
            discordChatIconId = chatIconManager.reserveChatIcon();
            chatIconManager.updateChatIcon(discordChatIconId, createDiscordChatIcon());
        }
        return chatIconTag(discordChatIconId);
    }

    private String chatIconTag(int registeredIconId)
    {
        final int spriteIndex = chatIconManager.chatIconIndex(registeredIconId);
        return spriteIndex < 0 ? "" : "<img=" + spriteIndex + ">";
    }

    private static BufferedImage createDiscordChatIcon()
    {
        final BufferedImage image = new BufferedImage(13, 13, BufferedImage.TYPE_INT_ARGB);
        final Graphics2D graphics = image.createGraphics();
        try
        {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setColor(new Color(88, 101, 242));
            graphics.fillRoundRect(1, 1, 11, 8, 4, 4);
            graphics.fillPolygon(new int[]{5, 6, 7}, new int[]{8, 11, 8}, 3);
            graphics.setColor(Color.WHITE);
            graphics.fillOval(4, 4, 2, 2);
            graphics.fillOval(8, 4, 2, 2);
            graphics.drawArc(4, 4, 6, 4, 190, 160);
        }
        finally
        {
            graphics.dispose();
        }
        return ImageUtil.outlineImage(image, new Color(33, 33, 33));
    }

    private static String colorHex(Color color)
    {
        final int rgb = (color == null ? 0x5865F2 : color.getRGB()) & 0xFFFFFF;
        return String.format(Locale.ROOT, "%06x", rgb);
    }

    private void rememberInjectedDiscordMessage(String senderName, String message)
    {
        final long now = System.currentTimeMillis();
        recentInjectedDiscordMessages.entrySet().removeIf(entry -> entry.getValue() < now);
        recentInjectedDiscordMessages.put(clanChatRelayMessageKey(senderName, message), now + TimeUnit.MINUTES.toMillis(1));
    }

    private boolean isRecentInjectedDiscordMessage(String senderName, String message)
    {
        final long now = System.currentTimeMillis();
        final String key = clanChatRelayMessageKey(senderName, message);
        final Long expiresAt = recentInjectedDiscordMessages.get(key);
        if (expiresAt == null || expiresAt < now)
        {
            recentInjectedDiscordMessages.remove(key);
            return false;
        }
        recentInjectedDiscordMessages.remove(key);
        return true;
    }

    private static String clanChatRelayMessageKey(String senderName, String message)
    {
        return normalizeName(senderName) + "|" + normalizeName(message);
    }

    // Bingo status overlay refresh

    void requestBingoStatusRefresh(boolean manual)
    {
        if (pluginSyncMode != PluginSyncMode.LEGACY)
        {
            requestPluginSync(manual);
            return;
        }
        requestBingoBoardRefresh(manual);
    }

    private void rescheduleBingoStatusRefresh()
    {
        if (bingoStatusTask != null)
        {
            bingoStatusTask.cancel(false);
            bingoStatusTask = null;
        }

        if (pluginSyncMode != PluginSyncMode.LEGACY)
        {
            return;
        }

        if (womExecutor == null)
        {
            return;
        }

        bingoStatusTask = womExecutor.scheduleWithFixedDelay(
            () -> requestBingoStatusRefresh(false),
            BINGO_STATUS_REFRESH_SECONDS,
            BINGO_STATUS_REFRESH_SECONDS,
            TimeUnit.SECONDS
        );
    }

    private void refreshBingoStatusState(String endpoint, String playerRsn, boolean manual)
    {
        try
        {
            final BingoOverlayState nextState = fetchBingoOverlayState(endpoint, playerRsn);
            bingoOverlayState = nextState;
        }
        catch (Exception ex)
        {
            bingoOverlayState = BingoOverlayState.hidden();
            if (config.debug() || manual)
            {
                log.warn("Failed to refresh bingo overlay state", ex);
            }
        }
        finally
        {
            bingoStatusRefreshInFlight.set(false);
        }
    }

    // Bingo board popup

    void toggleBingoBoardOverlay()
    {
        if (bingoBoardOverlayEnabled)
        {
            closeBingoBoardPopup();
            return;
        }

        if (!bingoBoardState.isVisible())
        {
            return;
        }
        bingoBoardOverlayEnabled = true;
        bingoBoardRevision = "";
        bingoBoardCachedPayload = "";
        SwingUtilities.invokeLater(() -> {
            if (!bingoBoardOverlayEnabled || !bingoBoardState.isVisible())
            {
                return;
            }
            if (bingoBoardPopup == null)
            {
                bingoBoardPopup = new ParentsGuildBoardPopup(this);
            }
            bingoBoardPopup.updateBoardState(bingoBoardState);
            bingoBoardPopup.setVisible(true);
            bingoBoardPopup.toFront();
        });
        rescheduleBingoBoardRefresh();
        requestBingoBoardRefresh(true);
    }

    boolean isBingoBoardOverlayEnabled()
    {
        return bingoBoardOverlayEnabled;
    }

    void onBingoBoardPopupClosed()
    {
        if (!bingoBoardOverlayEnabled && bingoBoardPopup == null)
        {
            return;
        }

        bingoBoardOverlayEnabled = false;
        if (bingoBoardTask != null)
        {
            bingoBoardTask.cancel(false);
            bingoBoardTask = null;
        }
        bingoBoardRefreshInFlight.set(false);
        bingoBoardPopup = null;
        pushPanelState();
    }

    private void closeBingoBoardPopup()
    {
        bingoBoardOverlayEnabled = false;
        if (bingoBoardTask != null)
        {
            bingoBoardTask.cancel(false);
            bingoBoardTask = null;
        }
        bingoBoardRefreshInFlight.set(false);
        SwingUtilities.invokeLater(() -> {
            if (bingoBoardPopup != null)
            {
                bingoBoardPopup.dispose();
                bingoBoardPopup = null;
            }
            pushPanelState();
        });
    }

    void requestBingoBoardRefresh(boolean manual)
    {
        final String offlinePlayer = womUpdatePlayerRsn();
        if (manual && isOfflineWomContext(offlinePlayer) && womExecutor != null && !womExecutor.isShutdown())
        {
            final String endpoint = resolveBingoBoardEndpoint();
            if (endpoint.isEmpty() || !bingoStatusRefreshInFlight.compareAndSet(false, true)) return;
            final long generation = gameAccountGeneration;
            womExecutor.execute(() -> refreshBingoBoardState(endpoint, offlinePlayer, true, generation));
            return;
        }
        if (pluginSyncMode != PluginSyncMode.LEGACY)
        {
            requestPluginSync(manual);
            return;
        }
        if (womExecutor == null)
        {
            return;
        }

        clientThread.invoke(() -> {
            final String endpoint = resolveBingoBoardEndpoint();
            final String playerRsn = currentLocalPlayerName();
            final ScheduledExecutorService executor = womExecutor;
            if (endpoint.isEmpty() || playerRsn.isEmpty() || client.getGameState() != GameState.LOGGED_IN
                || executor == null || !bingoStatusRefreshInFlight.compareAndSet(false, true))
            {
                return;
            }
            setGameAccount(playerRsn);
            final long generation = gameAccountGeneration;
            executor.execute(() -> refreshBingoBoardState(endpoint, playerRsn, manual, generation));
        });
    }

    private boolean isMatchedActiveBingoMember()
    {
        final BingoPanelState bingo = womPanelState.getBingo();
        return bingo != null && bingo.isActive() && bingo.isMatched();
    }

    private void applyBingoBoardState(BingoBoardState nextBoardState)
    {
        if (nextBoardState == bingoBoardState)
        {
            return;
        }
        final BingoBoardCell previousLanding = bingoBoardState.currentLanding();
        final BingoBoardCell nextLanding = nextBoardState.currentLanding();
        bingoBoardState = nextBoardState;
        discardObsoleteRaceMetricBatches(nextBoardState);
        dropTileEligibilityCacheAtMillis = 0L;
        if (previousLanding != null && (nextLanding == null
            || !metricProgressKey(previousLanding).equals(metricProgressKey(nextLanding))))
        {
            metricLocalGains.remove(metricProgressKey(previousLanding));
            metricLocalSessionIds.remove(metricProgressKey(previousLanding));
        }
        if (!nextBoardState.isVisible() && bingoBoardOverlayEnabled)
        {
            closeBingoBoardPopup();
        }
        else
        {
            updateBingoBoardPopup();
        }
    }

    private synchronized void discardObsoleteRaceMetricBatches(BingoBoardState state)
    {
        // A hidden/loading board is not evidence that the player's visit has ended.
        if (!state.isVisible() || gameAccount.isEmpty()) return;
        final BingoBoardCell current = state.currentLanding();
        boolean changed = false;
        for (PendingXpMetricBatch batch : new ArrayList<>(pendingXpMetricBatches.values()))
        {
            if (cleanText(batch.visitId).isEmpty() || !sameNormalizedName(batch.playerRsn, gameAccount)) continue;
            if (state.isChutesLadders() && current != null && !current.isCompleted()
                && current.getTileId().equals(batch.tileId) && current.getVisitId().equals(batch.visitId)) continue;
            if (!pendingXpMetricBatches.remove(batch.eventId, batch)) continue;
            pendingXpBatchByMetric.remove(batch.metricBatchKey, batch.eventId);
            final String key = batch.tileId + "|" + batch.visitId;
            metricLocalGains.remove(key);
            metricLocalSessionIds.remove(key);
            changed = true;
        }
        if (changed) schedulePendingXpMetricPersistence();
    }

    private boolean isGameAccount(String playerRsn)
    {
        return !gameAccount.isEmpty() && gameAccount.equals(normalizeName(playerRsn));
    }

    private boolean canSubmitToTile(BingoBoardCell cell, String playerRsn)
    {
        return cell != null && cell.isActionable() && !cell.isCompleted() && gameActionsAvailable() && isGameAccount(playerRsn)
            && (cell.isChutesLadders() ? isCurrentVisit(cell.getTileId(), cell.getVisitId())
                : bingoBoardState.isVisible() && !bingoBoardState.isChutesLadders());
    }

    private boolean canSubmitProofToTile(BingoBoardCell cell, String playerRsn)
    {
        return canSubmitToTile(cell, playerRsn)
            || (isGameAccount(playerRsn) && bingoBoardState.allowsAdditionalProof(cell));
    }

    private boolean isCurrentVisit(String tileId, String visitId)
    {
        final BingoBoardCell current = bingoBoardState.currentLanding();
        return current != null && !current.isCompleted()
            && current.getTileId().equals(tileId) && current.getVisitId().equals(visitId);
    }

    private static String metricProgressKey(BingoBoardCell cell)
    {
        return cell.isChutesLadders() ? cell.getTileId() + "|" + cell.getVisitId() : cell.getTileId();
    }

    private static void addVisitId(JsonObject payload, BingoBoardCell cell)
    {
        if (cell.isChutesLadders())
        {
            payload.addProperty("visitId", cell.getVisitId());
        }
    }

    private synchronized void setGameAccount(String playerRsn)
    {
        setGameAccount(playerRsn, false);
    }

    private synchronized void retainBoardForLogout()
    {
        if (gameAccount.isEmpty() && !offlineWomPlayerRsn.isEmpty()) return;
        final String player = cleanText(lastLoggedInRsn);
        final String pairing = isAttendancePairingConfigured(player) ? attendancePairingId() : "";
        final boolean retained = bingoBoardState.isVisible() && isGameAccount(player);
        setGameAccount("", retained);
        offlineWomPlayerRsn = retained ? player : "";
        offlineWomPairingId = retained ? pairing : "";
        if (retained) bingoBoardState = bingoBoardState.withMetricBaselineWarning(loggedOutBaselineWarning(bingoBoardState.getMetricBaselineWarning()));
    }

    private synchronized void setGameAccount(String playerRsn, boolean retainBoard)
    {
        lastLoggedInRsn = cleanText(playerRsn);
        final String normalized = normalizeName(playerRsn);
        final boolean retainSameAccount = !normalized.isEmpty() && sameNormalizedName(playerRsn, offlineWomPlayerRsn);
        final boolean hadOfflineContext = !offlineWomPlayerRsn.isEmpty();
        offlineWomPlayerRsn = "";
        offlineWomPairingId = "";
        if (gameAccount.equals(normalized))
        {
            if (hadOfflineContext && normalized.isEmpty() && !retainBoard) applyBingoBoardState(BingoBoardState.hidden());
            return;
        }
        gameAccount = normalized;
        gameAccountGeneration++;
        womBoardUpdateInFlight.set(false);
        gameSyncAfterFlight.set(false);
        pendingProof = null;
        proofReceipt = "";
        uiFeedback = "";
        uiFeedbackVersion++;
        proofRetrySafe = false;
        if (!retainBoard && !retainSameAccount)
        {
            lastBoardSyncMillis = 0;
            boardSyncError = false;
        }
        cancelPendingAttendancePairing();
        metricLocalGains.clear();
        metricLocalSessionIds.clear();
        completedDropItemDenyCache.clear();
        dropTileEligibilityCacheAtMillis = 0L;
        bingoBoardCachedPayload = "";
        // A hidden board cannot safely accept an "unchanged" response because it
        // no longer has the grid that response intentionally omits.
        bingoBoardRevision = "";
        bingoNotificationRevision = "";
        bingoOverlayState = BingoOverlayState.hidden();
        if (retainSameAccount)
        {
            bingoBoardState = bingoBoardState.withMetricBaselineWarning(bingoBoardState.getMetricBaselineWarning()
                .replace("You are logged out. Click Update WOM, then log back in.", "Log out, click Update WOM, then log back in."));
        }
        if (!retainBoard && !retainSameAccount) applyBingoBoardState(BingoBoardState.hidden());
        pushPanelState();
    }

    // Side-panel actions

    void openWebsiteBingoBoard()
    {
        openConfiguredWebsitePath("/bingo.php", "website bingo board");
    }

    boolean canUseConnectedWebsite()
    {
        return isAttendancePairingConfigured() && !resolveEndpointBase(config.websiteBaseUrl()).isEmpty();
    }

    int unreadPluginNotifications()
    {
        return canUseConnectedWebsite() ? unreadPluginNotifications : 0;
    }

    String connectedWebsiteAccountKey()
    {
        return canUseConnectedWebsite() ? gameAccountGeneration + ":" + attendancePairingId() : "";
    }

    void openPluginNotification(ParentsGuildInboxState.Item item)
    {
        if (item == null) return;
        final String target = cleanText(item.getTarget());
        if (target.matches("/(?:bingo|events|event|calendar|member-portal|member-profile)\\.php(?:\\?[A-Za-z0-9_=&%.-]+)?"))
        {
            openConnectedWebsitePath(target);
        }
    }

    private void openConnectedWebsitePath(String target)
    {
        final String base = resolveEndpointBase(config.websiteBaseUrl());
        final String normalPath = cleanWebsitePath(target);
        if (base.isEmpty() || normalPath.isEmpty()) return;
        final Runnable openNormally = () -> openFixedUrl(base + normalPath, "website");
        if (!connectedWebsiteOpening.compareAndSet(false, true)) return;
        final JsonObject extra = new JsonObject();
        extra.addProperty("target", target);
        requestPluginAccount("browserLink", extra, result -> {
            connectedWebsiteOpening.set(false);
            final String path = jsonString(result, "path");
            if (path.matches("/auth/plugin\\.php#code=[a-f0-9]{64}"))
            {
                // Only the short-lived handoff enters the browser, never the pairing secret.
                try { LinkBrowser.browse(base + path + "&next=" + urlEncode(normalPath)); }
                catch (IllegalArgumentException error) { openNormally.run(); }
            }
            else openNormally.run();
        }, error -> {
            connectedWebsiteOpening.set(false);
            openNormally.run();
        });
    }

    void loadPluginInbox(Consumer<ParentsGuildInboxState> onSuccess, Consumer<String> onFailure)
    {
        requestPluginAccount("inbox", new JsonObject(), result -> {
            final ParentsGuildInboxState state = parsePluginInbox(jsonObject(result, "inbox"));
            unreadPluginNotifications = state.getUnreadCount();
            pushPanelState();
            onSuccess.accept(state);
        }, onFailure);
    }

    void markPluginInboxRead(long throughId, Consumer<ParentsGuildInboxState> onSuccess, Consumer<String> onFailure)
    {
        final JsonObject extra = new JsonObject();
        extra.addProperty("throughId", Math.max(0L, throughId));
        requestPluginAccount("markRead", extra, result -> {
            final ParentsGuildInboxState state = parsePluginInbox(jsonObject(result, "inbox"));
            unreadPluginNotifications = state.getUnreadCount();
            pushPanelState();
            onSuccess.accept(state);
        }, onFailure);
    }

    static ParentsGuildInboxState parsePluginInbox(JsonObject inbox)
    {
        final List<ParentsGuildInboxState.Item> items = new ArrayList<>();
        if (inbox.has("items") && inbox.get("items").isJsonArray())
        {
            for (JsonElement value : inbox.getAsJsonArray("items"))
            {
                if (!value.isJsonObject() || items.size() >= 50) continue;
                final JsonObject item = value.getAsJsonObject();
                items.add(new ParentsGuildInboxState.Item(jsonString(item, "id"), jsonString(item, "title"),
                    jsonString(item, "message"), jsonString(item, "target"), jsonString(item, "createdAt"), jsonBoolean(item, "read")));
            }
        }
        return new ParentsGuildInboxState(Math.max(0, jsonInt(inbox, "unreadCount")),
            Math.max(0L, jsonLong(inbox, "throughId")), items);
    }

    private void requestPluginAccount(String action, JsonObject extra, Consumer<JsonObject> onSuccess, Consumer<String> onFailure)
    {
        clientThread.invoke(() -> {
            final String rsn = currentLocalPlayerName();
            final String base = resolveEndpointBase(config.websiteBaseUrl());
            if (!isAttendancePairingConfigured(rsn) || base.isEmpty() || womExecutor == null || womExecutor.isShutdown())
            {
                SwingUtilities.invokeLater(() -> onFailure.accept("Log in and connect Discord from Profile first."));
                return;
            }
            final long generation = gameAccountGeneration;
            final String pairingId = attendancePairingId();
            final JsonObject request = extra.deepCopy();
            request.addProperty("action", action);
            request.addProperty("playerRsn", rsn);
            request.addProperty("pairingId", pairingId);
            request.addProperty("pairingSecret", attendancePairingSecret());
            try
            {
                womExecutor.execute(() -> postJsonObjectAsync(base + "/api/integrations/plugin-account.php", request,
                response -> SwingUtilities.invokeLater(() -> {
                    if (!isCurrentPluginAccount(generation, rsn, pairingId, base))
                    {
                        onFailure.accept("Your account changed. Open this action again from Profile.");
                        return;
                    }
                    onSuccess.accept(response);
                }), error -> SwingUtilities.invokeLater(() -> {
                    onFailure.accept(isCurrentPluginAccount(generation, rsn, pairingId, base)
                        ? firstNonBlank(error.getMessage(), "Unable to contact the website. Try again.")
                        : "Your account changed. Open this action again from Profile.");
                })));
            }
            catch (RejectedExecutionException error)
            {
                SwingUtilities.invokeLater(() -> onFailure.accept("The plugin is stopping. Try again after it restarts."));
            }
        });
    }

    private boolean isCurrentPluginAccount(long generation, String rsn, String pairingId, String base)
    {
        return generation == gameAccountGeneration && isGameAccount(rsn) && pairingId.equals(attendancePairingId())
            && canUseConnectedWebsite() && base.equals(resolveEndpointBase(config.websiteBaseUrl()));
    }

    void openWebsiteHostEventRequest()
    {
        openConfiguredWebsitePath("/events.php?hostEvent=1", "event host request");
    }

    void openWebsiteHome()
    {
        openConfiguredWebsitePath("/", "website");
    }

    void openWebsiteProfile(ClanProfileState profile)
    {
        openConfiguredWebsitePath(websiteProfilePath(profile), "website profile");
    }

    void openDiscordInvite(String inviteCode)
    {
        openFixedUrl(discordInviteUrl(inviteCode), "Discord invite");
    }

    void openWomGroup(int groupId)
    {
        openFixedUrl(womGroupUrl(groupId), "WOM group");
    }

    void openWomCompetition(int competitionId)
    {
        openFixedUrl(womCompetitionUrl(competitionId), "WOM event");
    }

    String lastSeenAnnouncementMarker()
    {
        final String value = configManager.getConfiguration("parentsguild", "lastSeenAnnouncementMarker");
        return value == null ? "" : value.trim();
    }

    void markAnnouncementSeen(String marker)
    {
        final String cleaned = cleanText(marker);
        if (!cleaned.isEmpty())
        {
            configManager.setConfiguration("parentsguild", "lastSeenAnnouncementMarker", cleaned);
        }
    }

    private void openConfiguredWebsitePath(String path, String label)
    {
        final String base = resolveEndpointBase(config.websiteBaseUrl());
        final String cleanedPath = cleanWebsitePath(path);
        if (base.isEmpty() || cleanedPath.isEmpty())
        {
            notifier.notify("ParentsGuild: set the website base URL before opening " + cleanText(label) + ".");
            return;
        }
        if (canUseConnectedWebsite()) openConnectedWebsitePath(cleanedPath);
        else openFixedUrl(base + cleanedPath, label);
    }

    private void openFixedUrl(String url, String label)
    {
        final String cleanedUrl = cleanText(url);
        if (cleanedUrl.isEmpty())
        {
            notifier.notify("ParentsGuild: no " + cleanText(label) + " link is available.");
            return;
        }

        try
        {
            LinkBrowser.browse(cleanedUrl);
        }
        catch (IllegalArgumentException ex)
        {
            log.warn("Failed to open ParentsGuild link {}", cleanedUrl, ex);
            notifier.notify("ParentsGuild: failed to open " + cleanText(label) + ".");
        }
    }

    private static String websiteProfilePath(ClanProfileState profile)
    {
        if (profile == null || !profile.isAvailable() || profile.getMemberId() == null || profile.getMemberId().trim().isEmpty())
        {
            return "";
        }
        return "/member-profile.php?id=" + urlEncode(profile.getMemberId().trim());
    }

    private static String cleanWebsitePath(String path)
    {
        final String cleaned = cleanText(path);
        return cleaned.startsWith("/") && !cleaned.startsWith("//") ? cleaned : "";
    }

    static String discordInviteUrl(String inviteCode)
    {
        final String cleaned = cleanText(inviteCode);
        return cleaned.matches("[A-Za-z0-9-]{2,64}") ? "https://discord.gg/" + cleaned : "";
    }

    static String womGroupUrl(int groupId)
    {
        return groupId > 0 ? "https://wiseoldman.net/groups/" + groupId : "";
    }

    static String womCompetitionUrl(int competitionId)
    {
        return competitionId > 0 ? "https://wiseoldman.net/competitions/" + competitionId : "";
    }

    // Bingo board data

    private void rescheduleBingoBoardRefresh()
    {
        if (bingoBoardTask != null)
        {
            bingoBoardTask.cancel(false);
            bingoBoardTask = null;
        }

        // The status scheduler also refreshes the board when the board is enabled.
    }

    private void refreshBingoBoardState(String endpoint, String playerRsn, boolean manual, long generation)
    {
        try
        {
            final JsonObject payload = fetchBingoBoardPayload(endpoint, playerRsn);
            synchronized (this)
            {
                if (isBoardReadContextCurrent(playerRsn, generation))
                {
                    applyBingoBoardState(parseBingoBoardPayload(payload, playerRsn, endpoint));
                    if (payload.has("ok") && !jsonBoolean(payload, "ok")) recordBoardSyncError();
                    else recordBoardSync(payload);
                    pushPanelState();
                }
            }
        }
        catch (Exception ex)
        {
            if (config.debug() || manual)
            {
                log.warn("Failed to refresh bingo board overlay state", ex);
            }
            if (generation == gameAccountGeneration) recordBoardSyncError();
        }
        finally
        {
            bingoStatusRefreshInFlight.set(false);
        }
    }

    private void updateBingoBoardPopup()
    {
        if (SwingUtilities.isEventDispatchThread())
        {
            final ParentsGuildBoardPopup popup = bingoBoardPopup;
            if (popup != null)
            {
                popup.updateBoardState(bingoBoardState);
            }
            return;
        }

        SwingUtilities.invokeLater(this::updateBingoBoardPopup);
    }

    // Drop detection

    private void handleRewardContainer(int containerId, ItemContainer itemContainer)
    {
        final Map<Integer, Integer> currentItems = aggregateContainerItems(itemContainer);
        final Map<Integer, Integer> previousItems = rewardContainerSnapshots.get(containerId);
        if (currentItems.isEmpty())
        {
            rewardContainerSnapshots.remove(containerId);
            return;
        }

        rewardContainerSnapshots.put(containerId, currentItems);

        final List<ItemStack> gainedItems = new ArrayList<>();
        for (Map.Entry<Integer, Integer> entry : currentItems.entrySet())
        {
            final int itemId = entry.getKey();
            final int quantity = entry.getValue();
            final int previousQuantity = previousItems == null ? 0 : previousItems.getOrDefault(itemId, 0);
            final int gainedQuantity = quantity - previousQuantity;
            if (gainedQuantity > 0)
            {
                gainedItems.add(new ItemStack(itemId, gainedQuantity));
            }
        }

        if (!gainedItems.isEmpty())
        {
            handleLoot(rewardContainerSourceName(containerId), gainedItems);
        }
    }

    private void handleNpcInventoryReward(ItemContainer itemContainer)
    {
        final Map<Integer, Integer> currentItems = aggregateContainerItems(itemContainer);
        if (!inventorySnapshotInitialized)
        {
            inventorySnapshot.putAll(currentItems);
            inventorySnapshotInitialized = true;
            return;
        }

        final NpcInventoryRewardInteraction interaction = pendingNpcInventoryRewardInteraction;
        final boolean npcRewardWindowActive = interaction != null && interaction.getExpiresAtMillis() >= System.currentTimeMillis();
        if (interaction != null && !npcRewardWindowActive)
        {
            pendingNpcInventoryRewardInteraction = null;
        }
        final StorageWithdrawalInteraction storageWithdrawal = pendingStorageWithdrawalInteraction;
        if (storageWithdrawal != null && storageWithdrawal.getExpiresAtMillis() < System.currentTimeMillis())
        {
            pendingStorageWithdrawalInteraction = null;
        }

        final boolean recoveryActive = isRecoveryActive();
        if (recoveryActive)
        {
            debugLog("Skipping inventory gains from death recovery: {}", recoverySourceName());
            pendingRecoveryInteraction = null;
            inventorySnapshot.clear();
            inventorySnapshot.putAll(currentItems);
            return;
        }

        if (storageInterfaceOpen)
        {
            debugLog("Skipping inventory gains from storage withdrawal");
            inventorySnapshot.clear();
            inventorySnapshot.putAll(currentItems);
            return;
        }
        if (clueStashInteractionExpiresAtMillis >= System.currentTimeMillis())
        {
            debugLog("Skipping inventory gains from stash interaction");
            inventorySnapshot.clear();
            inventorySnapshot.putAll(currentItems);
            return;
        }
        clueStashInteractionExpiresAtMillis = 0L;

        final List<ItemStack> gainedItems = new ArrayList<>();
        for (Map.Entry<Integer, Integer> entry : currentItems.entrySet())
        {
            final int gainedQuantity = entry.getValue() - inventorySnapshot.getOrDefault(entry.getKey(), 0);
            if (gainedQuantity > 0 && isUntradeableItem(entry.getKey()) && !isPendingStorageWithdrawal(entry.getKey()))
            {
                gainedItems.add(new ItemStack(entry.getKey(), gainedQuantity));
            }
        }
        if (!gainedItems.isEmpty())
        {
            handleLoot(
                npcRewardWindowActive ? "NPC reward: " + interaction.getNpcName() : "Untradable inventory reward",
                gainedItems
            );
        }

        inventorySnapshot.clear();
        inventorySnapshot.putAll(currentItems);
    }

    private boolean isUntradeableItem(int itemId)
    {
        try
        {
            final ItemComposition item = itemManager.getItemComposition(canonicalItemId(itemId));
            return item != null && !item.isTradeable();
        }
        catch (RuntimeException ex)
        {
            debugLog("Could not determine whether item {} is tradable: {}", itemId, ex.getMessage());
            return false;
        }
    }

    private boolean isPendingStorageWithdrawal(int itemId)
    {
        final StorageWithdrawalInteraction withdrawal = pendingStorageWithdrawalInteraction;
        if (withdrawal == null || withdrawal.getExpiresAtMillis() < System.currentTimeMillis())
        {
            pendingStorageWithdrawalInteraction = null;
            return false;
        }

        try
        {
            final ItemComposition item = itemManager.getItemComposition(canonicalItemId(itemId));
            final String itemName = normalizeName(item != null ? item.getName() : "");
            if (!withdrawal.getItemName().equals(itemName))
            {
                return false;
            }
            pendingStorageWithdrawalInteraction = null;
            debugLog("Skipping untradable storage withdrawal for {}", item != null ? item.getName() : itemId);
            return true;
        }
        catch (RuntimeException ex)
        {
            debugLog("Could not match storage withdrawal for item {}: {}", itemId, ex.getMessage());
            return false;
        }
    }

    private boolean isRecoveryActive()
    {
        if (recoveryInterfaceOpen)
        {
            return true;
        }

        final RecoveryInteraction recovery = pendingRecoveryInteraction;
        if (recovery == null)
        {
            return false;
        }
        if (recovery.getExpiresAtMillis() >= System.currentTimeMillis())
        {
            return true;
        }

        pendingRecoveryInteraction = null;
        return false;
    }

    private boolean isDirectRecoveryInteraction(String menuOption, String menuTarget)
    {
        if (!RECOVERY_TARGET_NAMES.contains(menuTarget))
        {
            return false;
        }

        if ("death".equals(menuTarget))
        {
            return "talk-to".equals(menuOption);
        }

        return "open".equals(menuOption)
            || "collect".equals(menuOption)
            || "retrieve".equals(menuOption)
            || "claim".equals(menuOption);
    }

    private boolean isRecoveryCollectionOption(String menuOption)
    {
        return menuOption.startsWith("take")
            || "collect".equals(menuOption)
            || "retrieve".equals(menuOption)
            || "claim".equals(menuOption);
    }

    private String recoverySourceName()
    {
        final RecoveryInteraction recovery = pendingRecoveryInteraction;
        return recovery != null ? recovery.getSourceName() : "recovery interface";
    }

    private void captureInventorySnapshot()
    {
        inventorySnapshot.clear();
        inventorySnapshot.putAll(aggregateContainerItems(client.getItemContainer(net.runelite.api.InventoryID.INVENTORY.getId())));
        inventorySnapshotInitialized = true;
    }

    private static Map<Integer, Integer> aggregateContainerItems(ItemContainer itemContainer)
    {
        final Map<Integer, Integer> items = new LinkedHashMap<>();
        if (itemContainer == null || itemContainer.getItems() == null)
        {
            return items;
        }

        for (Item item : itemContainer.getItems())
        {
            if (item == null || item.getId() <= 0 || item.getQuantity() <= 0)
            {
                continue;
            }

            items.merge(item.getId(), item.getQuantity(), Integer::sum);
        }
        return items;
    }

    private static String rewardContainerSourceName(int containerId)
    {
        return BINGO_REWARD_CONTAINER_NAMES.getOrDefault(containerId, "Reward chest");
    }

    private void pushPanelState()
    {
        final ParentsGuildPanel panel = womPanel;
        if (panel == null)
        {
            return;
        }

        final WomPanelState state = womPanelState;
        SwingUtilities.invokeLater(() -> panel.updateState(state));
    }

    void startAttendanceTracking()
    {
        synchronized (attendanceLock)
        {
            if (attendanceSession.isActive() || !attendanceSession.getMembersByRsn().isEmpty()) return;
            attendanceSession = new AttendanceSessionState(true, Instant.now(), Collections.emptyMap());
            attendanceCaptureTick = 0L;
        }
        clientThread.invoke(this::captureVisibleAttendanceMembers);
        pushAttendanceState();
    }

    void resumeAttendanceTracking()
    {
        synchronized (attendanceLock)
        {
            if (attendanceSession.isActive() || attendanceSession.getMembersByRsn().isEmpty()) return;
            attendanceSession = new AttendanceSessionState(true, attendanceSession.getStartedAt(), attendanceSession.getMembersByRsn());
            attendanceCaptureTick = 0L;
        }
        clientThread.invoke(this::captureVisibleAttendanceMembers);
        pushAttendanceState();
    }

    void startNewAttendanceTracking(Instant expectedSessionStart)
    {
        synchronized (attendanceLock)
        {
            if (attendanceSession.isActive() || !Objects.equals(expectedSessionStart, attendanceSession.getStartedAt())) return;
            attendanceSession = new AttendanceSessionState(true, Instant.now(), Collections.emptyMap());
            attendanceCaptureTick = 0L;
        }
        clientThread.invoke(this::captureVisibleAttendanceMembers);
        pushAttendanceState();
    }

    void stopAttendanceTracking()
    {
        synchronized (attendanceLock)
        {
            attendanceSession = new AttendanceSessionState(
                false,
                attendanceSession.getStartedAt(),
                attendanceSession.getMembersByRsn()
            );
        }
        pushAttendanceState();
    }

    void stopAttendanceTracking(Instant submittedSessionStart)
    {
        synchronized (attendanceLock)
        {
            if (!Objects.equals(attendanceSession.getStartedAt(), submittedSessionStart)) return;
            attendanceSession = new AttendanceSessionState(false, attendanceSession.getStartedAt(), attendanceSession.getMembersByRsn());
        }
        pushAttendanceState();
    }

    AttendanceSessionState attendanceSessionState()
    {
        return attendanceSession;
    }

    String attendanceSubmitterRsn()
    {
        return cleanText(lastLoggedInRsn);
    }

    String attendancePairingStatus()
    {
        return isAttendancePairingConfigured(attendanceSubmitterRsn()) ? "Connected"
            : "Connected".equals(attendancePairingStatus) ? "Not connected"
            : firstNonBlank(attendancePairingStatus, "Not connected");
    }

    boolean isAttendancePairingConfigured()
    {
        return isAttendancePairingConfigured(attendanceSubmitterRsn());
    }

    boolean canConnectAttendanceDiscord()
    {
        return !attendanceSubmitterRsn().isEmpty() && !attendancePairingChecking;
    }

    void startAttendanceDiscordPairing()
    {
        final String endpoint = resolvePluginPairingEndpoint();
        if (endpoint.isEmpty() || womExecutor == null)
        {
            attendancePairingStatus = "Set a valid website base URL first.";
            pushPanelState();
            return;
        }
        clientThread.invoke(() -> {
            final String playerRsn = currentLocalPlayerName();
            if (playerRsn.isEmpty())
            {
                attendancePairingStatus = "Log in before connecting Discord.";
                pushPanelState();
                return;
            }
            lastLoggedInRsn = playerRsn;
            cancelPendingAttendancePairing();
            final long generation = gameAccountGeneration;
            final long attempt = attendancePairingAttempt;
            verifiedAttendancePairingId = "";
            attendancePairingStatus = "Sending Discord approval request...";
            pushPanelState();
            womExecutor.execute(() -> beginAttendanceDiscordPairing(endpoint, playerRsn, generation, attempt));
        });
    }

    void loadAttendanceSubmitterRsn(Consumer<String> callback)
    {
        clientThread.invoke(() -> {
            final String playerRsn = currentLocalPlayerName();
            if (!playerRsn.isEmpty())
            {
                lastLoggedInRsn = playerRsn;
            }
            SwingUtilities.invokeLater(() -> callback.accept(cleanText(lastLoggedInRsn)));
        });
    }

    void submitAttendanceRequest(AttendanceSubmission submission, Consumer<String> onSuccess, Consumer<String> onFailure)
    {
        final String endpoint = resolveAttendanceSubmissionEndpoint();
        if (endpoint.isEmpty() || womExecutor == null)
        {
            onFailure.accept("Set a valid website base URL before submitting attendance.");
            return;
        }

        clientThread.invoke(() -> {
            final String submitterRsn = currentLocalPlayerName();
            if (submitterRsn.isEmpty())
            {
                onFailure.accept("Log in before submitting attendance.");
                return;
            }
            if (!isAttendancePairingConfigured(submitterRsn))
            {
                onFailure.accept("Connect Discord from Profile before submitting.");
                return;
            }

            final JsonObject payload = new JsonObject();
            payload.addProperty("submitterRsn", submitterRsn);
            payload.addProperty("pairingId", attendancePairingId());
            payload.addProperty("pairingSecret", attendancePairingSecret());
            payload.addProperty("eventName", submission.getEventName());
            payload.addProperty("eventType", submission.getEventType());
            payload.addProperty("hostedBy", submission.getHostedBy());
            payload.addProperty("attendancePaste", submission.getAttendancePaste());
            womExecutor.execute(() -> submitAttendanceRequest(endpoint, payload, onSuccess, onFailure));
        });
    }

    private synchronized void cancelPendingAttendancePairing()
    {
        attendancePairingAttempt++;
        attendancePairingPollInFlight.set(false);
        attendancePairingChecking = false;
        if (attendancePairingPollTask != null)
        {
            attendancePairingPollTask.cancel(false);
            attendancePairingPollTask = null;
        }
        attendancePairingRequestId = "";
        attendancePairingSecret = "";
    }

    private boolean isCurrentAttendancePairingAttempt(String playerRsn, long generation, long attempt)
    {
        return generation == gameAccountGeneration && attempt == attendancePairingAttempt && isGameAccount(playerRsn);
    }

    private void beginAttendanceDiscordPairing(String endpoint, String playerRsn, long generation, long attempt)
    {
        final JsonObject payload = new JsonObject();
        payload.addProperty("action", "start");
        payload.addProperty("playerRsn", playerRsn);
        postJsonObjectAsync(endpoint, payload, result -> {
            final JsonObject pairing = jsonObject(result, "pairing");
            final String requestId = cleanText(jsonString(pairing, "requestId"));
            final String secret = cleanText(jsonString(pairing, "pairingSecret"));
            if (requestId.isEmpty() || secret.isEmpty())
            {
                throw new IllegalStateException("The website did not create a pairing request.");
            }
            synchronized (this)
            {
                if (!isCurrentAttendancePairingAttempt(playerRsn, generation, attempt)) return;
                attendancePairingRequestId = requestId;
                attendancePairingSecret = secret;
                attendancePairingStatus = "Check your Discord DMs. If they are disabled, check the clan bot channel for your approval request.";
                scheduleAttendancePairingPoll(endpoint, playerRsn, generation, attempt, requestId, secret);
            }
            pushPanelState();
        }, ex -> {
            synchronized (this)
            {
                if (!isCurrentAttendancePairingAttempt(playerRsn, generation, attempt)) return;
                attendancePairingStatus = firstNonBlank(ex.getMessage(), "Unable to start Discord pairing.");
            }
            pushPanelState();
        });
    }

    private void scheduleAttendancePairingPoll(String endpoint, String playerRsn, long generation, long attempt, String requestId, String secret)
    {
        if (womExecutor == null || womExecutor.isShutdown()) return;
        if (attendancePairingPollTask != null)
        {
            attendancePairingPollTask.cancel(false);
        }
        attendancePairingPollTask = womExecutor.scheduleWithFixedDelay(
            () -> pollAttendanceDiscordPairing(endpoint, playerRsn, generation, attempt, requestId, secret), 2, 3, TimeUnit.SECONDS
        );
    }

    private void pollAttendanceDiscordPairing(String endpoint, String playerRsn, long generation, long attempt, String requestId, String secret)
    {
        if (!isCurrentAttendancePairingAttempt(playerRsn, generation, attempt)
            || !attendancePairingPollInFlight.compareAndSet(false, true)) return;
        final JsonObject payload = new JsonObject();
        payload.addProperty("action", "status");
        payload.addProperty("requestId", requestId);
        payload.addProperty("pairingSecret", secret);
        postJsonObjectAsync(endpoint, payload, result -> {
            if (isCurrentAttendancePairingAttempt(playerRsn, generation, attempt)) attendancePairingPollInFlight.set(false);
            final String status = cleanText(jsonString(jsonObject(result, "pairing"), "status"));
            synchronized (this)
            {
                if (!isCurrentAttendancePairingAttempt(playerRsn, generation, attempt)) return;
                if ("approved".equals(status))
                {
                    configManager.setConfiguration("parentsguild", "attendancePairingRsn", playerRsn);
                    configManager.setConfiguration("parentsguild", "attendancePairingId", requestId);
                    configManager.setConfiguration("parentsguild", "attendancePairingSecret", secret);
                    verifiedAttendancePairingId = requestId;
                    attendancePairingStatus = "Connected";
                    cancelPendingAttendancePairing();
                }
                else if ("denied".equals(status) || "expired".equals(status) || "revoked".equals(status))
                {
                    attendancePairingStatus = "revoked".equals(status) ? "Authorization revoked. Reconnect Discord."
                        : "denied".equals(status) ? "Discord pairing was denied." : "Discord pairing expired. Try again.";
                    cancelPendingAttendancePairing();
                }
            }
            pushPanelState();
        }, ex -> {
            if (isCurrentAttendancePairingAttempt(playerRsn, generation, attempt)) attendancePairingPollInFlight.set(false);
            // Keep polling after a transient network failure while the approval is still valid.
        });
    }

    private boolean isAttendancePairingConfigured(String playerRsn)
    {
        return !playerRsn.isEmpty()
            && !verifiedAttendancePairingId.isEmpty()
            && verifiedAttendancePairingId.equals(attendancePairingId())
            && normalizeName(playerRsn).equals(normalizeName(configManager.getConfiguration("parentsguild", "attendancePairingRsn")))
            && !attendancePairingId().isEmpty()
            && !attendancePairingSecret().isEmpty();
    }

    private void verifySavedAttendancePairing()
    {
        final String endpoint = resolvePluginPairingEndpoint();
        final String pairingId = attendancePairingId();
        final String secret = attendancePairingSecret();
        if (womExecutor == null || endpoint.isEmpty() || pairingId.isEmpty() || secret.isEmpty())
        {
            return;
        }
        attendancePairingStatus = "Checking saved connection...";
        attendancePairingChecking = true;
        final long generation = gameAccountGeneration;
        final long attempt = attendancePairingAttempt;
        final JsonObject payload = new JsonObject();
        payload.addProperty("action", "status");
        payload.addProperty("requestId", pairingId);
        payload.addProperty("pairingSecret", secret);
        postJsonObjectAsync(endpoint, payload, result -> {
            if (generation != gameAccountGeneration || attempt != attendancePairingAttempt) return;
            final String status = jsonString(jsonObject(result, "pairing"), "status");
            if (pairingId.equals(attendancePairingId()) && attendancePairingRequestId.isEmpty())
            {
                verifiedAttendancePairingId = "approved".equals(status) ? pairingId : "";
                attendancePairingStatus = "approved".equals(status) ? "Connected" : "Not connected";
            }
            attendancePairingChecking = false;
            pushPanelState();
        }, ex -> {
            if (generation != gameAccountGeneration || attempt != attendancePairingAttempt) return;
            attendancePairingStatus = "Could not verify saved connection. Try again.";
            attendancePairingChecking = false;
            pushPanelState();
        });
    }

    private String attendancePairingId()
    {
        return cleanText(configManager.getConfiguration("parentsguild", "attendancePairingId"));
    }

    private String attendancePairingSecret()
    {
        return cleanText(configManager.getConfiguration("parentsguild", "attendancePairingSecret"));
    }

    void setBingoTileWorking(BingoBoardCell cell, boolean working, Runnable onFinished)
    {
        clientThread.invoke(() -> {
            final String playerRsn = currentLocalPlayerName();
            if (!canSubmitToTile(cell, playerRsn))
            {
                SwingUtilities.invokeLater(onFinished);
                return;
            }
            final String base = resolveEndpointBase(config.websiteBaseUrl());
            if (base.isEmpty() || womExecutor == null || !isAttendancePairingConfigured(playerRsn))
            {
                SwingUtilities.invokeLater(() -> {
                    JOptionPane.showMessageDialog(dialogParent(), ParentsGuildUi.dialogMessage("Connect Discord from Profile before marking a tile."), "Tile activity", JOptionPane.INFORMATION_MESSAGE);
                    onFinished.run();
                });
                return;
            }
            final JsonObject payload = new JsonObject();
            payload.addProperty("tileId", cell.getTileId());
            addVisitId(payload, cell);
            payload.addProperty("working", working);
            payload.addProperty("playerRsn", playerRsn);
            payload.addProperty("pairingId", attendancePairingId());
            payload.addProperty("pairingSecret", attendancePairingSecret());
            womExecutor.execute(() -> {
                try
                {
                    if (!canSubmitToTile(cell, playerRsn))
                    {
                        SwingUtilities.invokeLater(onFinished);
                        return;
                    }
                    postJsonObjectAsync(base + "/api/integrations/bingo-working.php", payload, response -> {
                        if (!queueBingoActionBoardPatch(response, playerRsn))
                        {
                            requestBingoBoardRefresh(true);
                        }
                        SwingUtilities.invokeLater(onFinished);
                    }, error -> {
                        SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(dialogParent(),
                            ParentsGuildUi.dialogMessage(firstNonBlank(error.getMessage(), "Could not update tile activity.")), "Tile activity", JOptionPane.ERROR_MESSAGE));
                        SwingUtilities.invokeLater(onFinished);
                    });
                }
                catch (Exception ex)
                {
                    SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(dialogParent(),
                        ParentsGuildUi.dialogMessage(firstNonBlank(ex.getMessage(), "Could not update tile activity.")), "Tile activity", JOptionPane.ERROR_MESSAGE));
                    SwingUtilities.invokeLater(onFinished);
                }
            });
        });
    }

    private void captureVisibleAttendanceMembers()
    {
        if (!attendanceSession.isActive() || attendanceRosterNames.isEmpty())
        {
            return;
        }

        final Instant now = Instant.now();
        final Map<String, AttendanceMemberState> captured = new LinkedHashMap<>();
        synchronized (attendanceLock)
        {
            final List<Player> visiblePlayers = new ArrayList<>(client.getPlayers());
            final Player localPlayer = client.getLocalPlayer();
            if (localPlayer != null && !visiblePlayers.contains(localPlayer))
            {
                visiblePlayers.add(localPlayer);
            }
            for (Player player : visiblePlayers)
            {
                if (player == null)
                {
                    continue;
                }
                final String normalized = normalizeName(player.getName());
                final String rosterRsn = attendanceRosterNames.get(normalized);
                if (rosterRsn == null || rosterRsn.isEmpty())
                {
                    continue;
                }
                final AttendanceMemberState existing = attendanceSession.getMembersByRsn().get(normalized);
                captured.put(normalized, new AttendanceMemberState(
                    rosterRsn,
                    existing == null ? now : existing.getFirstSeenAt(),
                    now
                ));
            }
            if (captured.isEmpty())
            {
                return;
            }

            final Map<String, AttendanceMemberState> nextMembers = new LinkedHashMap<>(attendanceSession.getMembersByRsn());
            nextMembers.putAll(captured);
            attendanceSession = new AttendanceSessionState(
                true,
                attendanceSession.getStartedAt(),
                Collections.unmodifiableMap(nextMembers)
            );
        }
        pushAttendanceState();
    }

    private void pushAttendanceState()
    {
        final ParentsGuildPanel panel = womPanel;
        if (panel != null)
        {
            SwingUtilities.invokeLater(panel::updateAttendanceState);
        }
    }

    private void submitAttendanceRequest(String endpoint, JsonObject payload, Consumer<String> onSuccess, Consumer<String> onFailure)
    {
        final Request request = new Request.Builder()
            .url(endpoint)
            .header("Accept", "application/json")
            .post(RequestBody.create(JSON, gson.toJson(payload)))
            .build();
        enqueueWebsiteRequest(request, (code, body) -> {
            if (code < 200 || code >= 300)
            {
                final JsonObject error = parseResponseJson(body);
                throw new IllegalStateException(firstNonBlank(jsonString(error, "error"), "HTTP " + code));
            }
            final JsonObject result = parseResponseJson(body);
            final JsonObject submission = jsonObject(result, "request");
            final int attendeeCount = Math.max(0, jsonInt(submission, "attendeeCount"));
            SwingUtilities.invokeLater(() -> onSuccess.accept(
                attendeeCount + " attendee" + (attendeeCount == 1 ? " was" : "s were") + " submitted for admin approval."
            ));
        }, ex -> {
            SwingUtilities.invokeLater(() -> onFailure.accept(firstNonBlank(ex.getMessage(), "Attendance submission failed.")));
        });
    }

    private void handleLoot(String sourceName, Collection<ItemStack> items)
    {
        final boolean bingoDropsEnabled = config.enableBingoDrops();
        final boolean lifetimeLootEnabled = config.enableLifetimeLoot();
        if (!bingoDropsEnabled && !lifetimeLootEnabled)
        {
            return;
        }

        if (client.getGameState() != GameState.LOGGED_IN)
        {
            return;
        }

        final String bingoEndpoint = bingoDropsEnabled ? resolveBingoDropEndpoint() : "";
        final String lifetimeEndpoint = lifetimeLootEnabled ? resolveLifetimeLootEndpoint() : "";
        final Player localPlayer = client.getLocalPlayer();
        if (localPlayer == null || items == null || items.isEmpty())
        {
            debugLog("Skipping loot submission because player/items were incomplete.");
            return;
        }
        if ((bingoDropsEnabled && !isConfiguredForSubmission(bingoEndpoint))
            || (lifetimeLootEnabled && !isConfiguredForSubmission(lifetimeEndpoint)))
        {
            warnConfigIncomplete("ParentsGuild: set the website URL in plugin config.");
            return;
        }

        final String playerRsn = cleanText(localPlayer.getName());
        final String cleanedSourceName = normalizeSourceName(sourceName);
        if (playerRsn.isEmpty())
        {
            debugLog("Skipping loot submission because the player RSN was blank.");
            return;
        }

        purgeExpiredRecentDropEvents();
        final List<PendingDrop> drops = new ArrayList<>();
        for (ItemStack item : items)
        {
            if (item == null || item.getId() <= 0 || item.getQuantity() <= 0)
            {
                continue;
            }

            final int canonicalItemId = canonicalItemId(item.getId());
            if (canonicalItemId <= 0)
            {
                continue;
            }

            final ItemComposition composition = itemManager.getItemComposition(canonicalItemId);
            final String itemName = cleanText(composition != null ? composition.getName() : "");
            if (itemName.isEmpty())
            {
                continue;
            }

            final String capturedAtUtc = CAPTURED_AT_FORMAT.format(Instant.now().truncatedTo(ChronoUnit.SECONDS));
            final String eventId = buildEventId(cleanedSourceName, playerRsn, canonicalItemId, item.getQuantity(), capturedAtUtc);
            if (recentDropEventIds.putIfAbsent(eventId, System.currentTimeMillis()) != null)
            {
                debugLog("Skipping duplicate in-memory loot event {} for {}", eventId, itemName);
                continue;
            }

            final long unitValue = Math.max(0L, itemManager.getItemPrice(canonicalItemId));
            drops.add(new PendingDrop(eventId, canonicalItemId, item.getQuantity(), itemName, unitValue, capturedAtUtc, captureDropLocation(localPlayer)));
        }

        if (drops.isEmpty())
        {
            debugLog("No eligible item stacks found for loot event from {}", cleanedSourceName);
            return;
        }

        if (womExecutor == null)
        {
            debugLog("Skipping loot submissions because the plugin executor is unavailable.");
            return;
        }

        final BingoBoardState boardAtDrop = bingoBoardState;
        final BingoBoardCell landingAtDrop = boardAtDrop.currentLanding();
        womExecutor.execute(() -> {
            final List<PendingDrop> bingoDrops = new ArrayList<>();
            if (bingoDropsEnabled && boardAtDrop.isVisible() && isGameAccount(playerRsn))
            {
                if (boardAtDrop.isChutesLadders())
                {
                    if (canSubmitToTile(landingAtDrop, playerRsn))
                    {
                        for (PendingDrop drop : drops)
                        {
                            if (landingAtDrop.acceptsDrop(drop.getItemId()))
                            {
                                bingoDrops.add(drop);
                            }
                        }
                    }
                }
                else if (!bingoBoardState.isChutesLadders())
                {
                    bingoDrops.addAll(filterDropsForIncompleteBingoTiles(playerRsn, drops));
                }
            }
            if (!bingoDrops.isEmpty())
            {
                submitEligibleDropScreenshots(bingoEndpoint, playerRsn, cleanedSourceName, bingoDrops, landingAtDrop);
            }
            if (lifetimeLootEnabled)
            {
                // A verified Bingo drop should appear in Lifetime Loot immediately;
                // ordinary drops are sent together on the five-minute queue.
                queueLifetimeLoot(lifetimeEndpoint, playerRsn, cleanedSourceName, drops, !bingoDrops.isEmpty());
            }
        });
    }

    private DropLocation captureDropLocation(Player localPlayer)
    {
        WorldPoint location = localPlayer.getWorldLocation();
        if (localPlayer.getWorldView().getId() != WorldView.TOPLEVEL)
        {
            final WorldEntity boat = client.getTopLevelWorldView()
                .worldEntities()
                .byIndex(localPlayer.getWorldView().getId());
            if (boat != null)
            {
                location = WorldPoint.fromLocalInstance(client, boat.getLocalLocation());
            }
        }
        if (location == null)
        {
            return new DropLocation(client.getWorld(), 0, 0, 0);
        }
        return new DropLocation(client.getWorld(), location.getX(), location.getY(), location.getPlane());
    }

    private void submitEligibleDropScreenshots(String dropEndpoint, String playerRsn, String sourceName, List<PendingDrop> drops,
        BingoBoardCell landing)
    {
        if (drops.isEmpty())
        {
            debugLog("Skipping bingo drop screenshot because no dropped items matched incomplete drop tiles.");
            return;
        }

        requestPrivacyAwareScreenshot((Image image) -> {
            try
            {
                if (image == null)
                {
                    log.warn("RuneLite did not supply a frame for bingo drop capture.");
                    return;
                }

                final byte[] screenshotBytes = toPngBytes(image);
                for (PendingDrop drop : drops)
                {
                    submitDrop(dropEndpoint, playerRsn, sourceName, drop, screenshotBytes, landing);
                }
            }
            catch (IOException ex)
            {
                log.warn("Failed to encode bingo drop screenshot", ex);
            }
        });
    }

    private List<PendingDrop> filterDropsForIncompleteBingoTiles(String playerRsn, List<PendingDrop> drops)
    {
        if (drops.isEmpty())
        {
            return drops;
        }

        purgeExpiredCompletedDropDenyCache();
        final List<PendingDrop> notKnownCompletedDrops = new ArrayList<>();
        for (PendingDrop drop : drops)
        {
            if (completedDropItemDenyCache.containsKey(drop.getItemId()))
            {
                debugLog("Skipping bingo drop screenshot for item {} ({}) because this drop item was recently confirmed complete.", drop.getItemId(), drop.getItemName());
                continue;
            }
            notKnownCompletedDrops.add(drop);
        }
        if (notKnownCompletedDrops.isEmpty())
        {
            return new ArrayList<>();
        }

        final String boardEndpoint = resolveBingoBoardEndpoint();
        if (boardEndpoint.isEmpty())
        {
            return new ArrayList<>();
        }

        try
        {
            final Set<Integer> eligibleItemIds = incompleteDropTileItemIds(boardEndpoint, playerRsn);
            final List<PendingDrop> eligibleDrops = new ArrayList<>();
            for (PendingDrop drop : notKnownCompletedDrops)
            {
                if (eligibleItemIds.contains(drop.getItemId()))
                {
                    eligibleDrops.add(drop);
                }
                else
                {
                    debugLog("Skipping bingo drop screenshot for item {} ({}) because no incomplete matching tile is active.", drop.getItemId(), drop.getItemName());
                }
            }
            return eligibleDrops;
        }
        catch (IOException ex)
        {
            log.warn("Failed to check bingo board before drop screenshot; skipping screenshot to avoid invalid proof capture.", ex);
            return new ArrayList<>();
        }
    }

    private Set<Integer> incompleteDropTileItemIds(String boardEndpoint, String playerRsn) throws IOException
    {
        final long now = System.currentTimeMillis();
        final Set<Integer> cachedItemIds = dropTileEligibilityCache;
        if ((now - dropTileEligibilityCacheAtMillis) < DROP_TILE_ELIGIBILITY_CACHE_MILLIS)
        {
            return cachedItemIds;
        }

        final Set<Integer> boardItemIds = cachedBingoBoardDropTileItemIds();
        if (boardItemIds != null)
        {
            dropTileEligibilityCache = boardItemIds;
            dropTileEligibilityCacheAtMillis = now;
            return boardItemIds;
        }

        final Set<Integer> itemIds = fetchIncompleteDropTileItemIds(boardEndpoint, playerRsn);
        dropTileEligibilityCache = itemIds;
        dropTileEligibilityCacheAtMillis = now;
        return itemIds;
    }

    private Set<Integer> fetchIncompleteDropTileItemIds(String endpoint, String playerRsn) throws IOException
    {
        final String url = endpoint + (endpoint.contains("?") ? "&" : "?") + "playerRsn=" + URLEncoder.encode(playerRsn, StandardCharsets.UTF_8.toString());
        final Request request = new Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .build();

        try (Response response = okHttpClient.newCall(request).execute())
        {
            final String responseBody = response.body() != null ? response.body().string() : "";
            if (!response.isSuccessful())
            {
                throw new IOException("HTTP " + response.code() + " for " + endpoint + ": " + responseBody);
            }

            final JsonObject payload = parseResponseJson(responseBody);
            if (!jsonBoolean(payload, "active") || !jsonBoolean(payload, "matched") || "chutes_ladders".equals(gameType(payload)))
            {
                return new HashSet<>();
            }

            final Set<Integer> itemIds = new HashSet<>();
            final JsonObject team = jsonObject(payload, "team");
            for (JsonElement rowElement : jsonArray(team, "grid"))
            {
                if (!rowElement.isJsonArray())
                {
                    continue;
                }

                for (JsonElement tileElement : rowElement.getAsJsonArray())
                {
                    if (!tileElement.isJsonObject())
                    {
                        continue;
                    }

                    final JsonObject tile = tileElement.getAsJsonObject();
                    final String tileType = normalizeName(jsonString(tile, "tileType"));
                    if (!("drop".equals(tileType) || "multi_item".equals(tileType)) || bingoDropTileIsComplete(tile))
                    {
                        continue;
                    }

                    final int dropItemId = jsonInt(tile, "dropItemId");
                    if (dropItemId > 0)
                    {
                        itemIds.add(dropItemId);
                    }
                    if ("multi_item".equals(tileType))
                    {
                        itemIds.addAll(multiItemTileItemIds(tile));
                    }
                }
            }
            return itemIds;
        }
    }

    private static boolean bingoDropTileIsComplete(JsonObject tile)
    {
        if (jsonBoolean(tile, "isCompleted"))
        {
            return true;
        }

        final int requiredCompletions = Math.max(1, jsonInt(tile, "requiredCompletions"));
        return jsonInt(tile, "approvedCompletions") >= requiredCompletions;
    }

    private static Set<Integer> multiItemTileItemIds(JsonObject tile)
    {
        final Set<Integer> itemIds = new HashSet<>();
        for (JsonElement itemElement : jsonArray(tile, "multiItems"))
        {
            if (!itemElement.isJsonObject())
            {
                continue;
            }

            final int itemId = jsonInt(itemElement.getAsJsonObject(), "itemId");
            if (itemId > 0)
            {
                itemIds.add(itemId);
            }
        }
        return itemIds;
    }

    private static String multiItemTileLabel(JsonObject tile)
    {
        final List<String> labels = new ArrayList<>();
        for (JsonElement itemElement : jsonArray(tile, "multiItems"))
        {
            if (!itemElement.isJsonObject())
            {
                continue;
            }

            final JsonObject item = itemElement.getAsJsonObject();
            final String label = firstNonBlank(
                jsonString(item, "itemName"),
                jsonString(item, "label"),
                jsonString(item, "pageTitle")
            );
            if (!label.isEmpty())
            {
                labels.add(label);
            }
        }
        if (labels.isEmpty())
        {
            return "";
        }
        if (labels.size() == 1)
        {
            return labels.get(0);
        }
        return labels.get(0) + " / " + labels.get(1) + (labels.size() > 2 ? " +" + (labels.size() - 2) : "");
    }

    private static List<BingoBoardItem> parseMultiItemTileItems(JsonObject tile)
    {
        final List<BingoBoardItem> items = new ArrayList<>();
        for (JsonElement itemElement : jsonArray(tile, "multiItems"))
        {
            if (!itemElement.isJsonObject())
            {
                continue;
            }

            final JsonObject item = itemElement.getAsJsonObject();
            final int itemId = jsonInt(item, "itemId");
            if (itemId <= 0)
            {
                continue;
            }
            final String itemName = firstNonBlank(
                jsonString(item, "itemName"),
                jsonString(item, "label"),
                jsonString(item, "pageTitle"),
                "Item " + itemId
            );
            items.add(new BingoBoardItem(itemId, itemName));
        }
        return items;
    }

    private void rememberCompletedDropItem(int itemId)
    {
        if (itemId > 0)
        {
            completedDropItemDenyCache.put(itemId, System.currentTimeMillis());
            dropTileEligibilityCacheAtMillis = 0L;
        }
    }

    private void purgeExpiredCompletedDropDenyCache()
    {
        final long cutoff = System.currentTimeMillis() - COMPLETED_DROP_DENY_CACHE_MILLIS;
        completedDropItemDenyCache.entrySet().removeIf((entry) -> entry.getValue() < cutoff);
    }

    private void submitDrop(String endpoint, String playerRsn, String sourceName, PendingDrop drop, byte[] screenshotBytes,
        BingoBoardCell landing)
    {
        if (landing != null ? !canSubmitToTile(landing, playerRsn)
            : !isGameAccount(playerRsn) || !bingoBoardState.isVisible() || bingoBoardState.isChutesLadders())
        {
            return;
        }
        final MultipartBody.Builder body = new MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("source", "runelite_plugin")
            .addFormDataPart("eventId", drop.getEventId())
            .addFormDataPart("playerRsn", playerRsn)
            .addFormDataPart("itemId", Integer.toString(drop.getItemId()))
            .addFormDataPart("itemName", drop.getItemName())
            .addFormDataPart("quantity", Integer.toString(drop.getQuantity()))
            .addFormDataPart("sourceName", sourceName)
            .addFormDataPart("capturedAtUtc", drop.getCapturedAtUtc())
            .addFormDataPart("worldId", Integer.toString(drop.getLocation().getWorldId()))
            .addFormDataPart("worldX", Integer.toString(drop.getLocation().getX()))
            .addFormDataPart("worldY", Integer.toString(drop.getLocation().getY()))
            .addFormDataPart("plane", Integer.toString(drop.getLocation().getPlane()))
            .addFormDataPart("proof", "parentsguild-bingo-drop.png", RequestBody.create(PNG, screenshotBytes));
        if (landing != null)
        {
            body.addFormDataPart("tileId", landing.getTileId());
            body.addFormDataPart("visitId", landing.getVisitId());
        }

        final Request request = new Request.Builder()
            .url(endpoint)
            .header("Accept", "application/json")
            .post(body.build())
            .build();

        okHttpClient.newCall(request).enqueue(new Callback()
        {
            @Override
            public void onFailure(Call call, IOException e)
            {
                log.warn("Bingo drop submission failed", e);
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException
            {
                try (Response httpResponse = response)
                {
                    final String responseBody = httpResponse.body() != null ? httpResponse.body().string() : "";
                    if (!httpResponse.isSuccessful())
                    {
                        log.warn("Bingo drop endpoint returned HTTP {}: {}", httpResponse.code(), responseBody);
                        return;
                    }

                    final JsonObject responseJson = parseResponseJson(responseBody);
                    final String outcome = jsonString(responseJson, "outcome");
                    if ("matched".equals(outcome))
                    {
                        final String teamName = jsonString(responseJson, "teamName");
                        final String memberRsn = jsonString(responseJson, "memberRsn");
                        notifier.notify("ParentsGuild: bingo matched " + (teamName.isEmpty() ? "team" : teamName) + " / " + (memberRsn.isEmpty() ? playerRsn : memberRsn));
                        if (!queueBingoActionBoardPatch(responseJson, playerRsn))
                        {
                            requestBingoStatusRefresh(true);
                        }
                        return;
                    }

                    if ("duplicate".equals(outcome) || "no_match".equals(outcome))
                    {
                        final String reason = jsonString(responseJson, "reason");
                        if (normalizeName(reason).contains("already complete"))
                        {
                            rememberCompletedDropItem(drop.getItemId());
                        }
                        debugLog("Quiet bingo drop outcome={} item={} response={}", outcome, drop.getItemName(), responseBody);
                        return;
                    }

                    log.warn("Unexpected bingo drop response: {}", responseBody);
                }
            }
        });
    }

    private void persistPendingLifetimeLoot()
    {
        if (configManager != null)
        {
            configManager.setConfiguration("parentsguild", LIFETIME_LOOT_CONFIG_KEY, gson.toJson(lifetimeLootQueue));
        }
    }

    private void loadPendingLifetimeLoot()
    {
        if (configManager == null) return;
        restorePendingLifetimeLoot(configManager.getConfiguration("parentsguild", LIFETIME_LOOT_CONFIG_KEY));
        synchronized (lifetimeLootLock)
        {
            if (!lifetimeLootQueue.isEmpty())
            {
                lifetimeLootFlushTask = womExecutor.schedule(this::flushLifetimeLootQueue, LIFETIME_LOOT_RETRY_MILLIS, TimeUnit.MILLISECONDS);
            }
        }
    }

    private void restorePendingLifetimeLoot(String stored)
    {
        if (stored == null || stored.trim().isEmpty()) return;
        synchronized (lifetimeLootLock)
        {
            try
            {
                final JsonElement parsed = gson.fromJson(stored, JsonElement.class);
                if (parsed == null || !parsed.isJsonArray()) return;
                for (JsonElement element : parsed.getAsJsonArray())
                {
                    final QueuedLifetimeLoot queued = gson.fromJson(element, QueuedLifetimeLoot.class);
                    if (queued != null && !cleanText(queued.getEndpoint()).isEmpty() && !cleanText(queued.getPlayerRsn()).isEmpty()
                        && queued.getDrop() != null && queued.getDrop().getLocation() != null
                        && !cleanText(queued.getDrop().getEventId()).isEmpty() && queued.getDrop().getQuantity() > 0)
                    {
                        lifetimeLootQueue.add(queued);
                    }
                }
            }
            catch (RuntimeException ex)
            {
                log.warn("Unable to restore pending ParentsGuild Lifetime Loot", ex);
            }
        }
    }

    private void queueLifetimeLoot(String endpoint, String playerRsn, String sourceName, List<PendingDrop> drops, boolean flushImmediately)
    {
        if (drops.isEmpty())
        {
            return;
        }

        final boolean seasonalWorld = client.getWorldType().contains(WorldType.SEASONAL);
        synchronized (lifetimeLootLock)
        {
            if (lifetimeLootStopping) return;
            for (PendingDrop drop : drops)
            {
                lifetimeLootQueue.add(new QueuedLifetimeLoot(endpoint, playerRsn, sourceName, drop, seasonalWorld));
            }
            persistPendingLifetimeLoot();

            if (flushImmediately)
            {
                if (lifetimeLootFlushTask != null)
                {
                    lifetimeLootFlushTask.cancel(false);
                    lifetimeLootFlushTask = null;
                }
            }
            else if (lifetimeLootFlushTask == null || lifetimeLootFlushTask.isDone())
            {
                lifetimeLootFlushTask = womExecutor.schedule(
                    this::flushLifetimeLootQueue,
                    LIFETIME_LOOT_BATCH_MILLIS,
                    TimeUnit.MILLISECONDS
                );
            }
        }
        if (flushImmediately) flushLifetimeLootQueue();
    }

    private void flushLifetimeLootQueue()
    {
        final List<QueuedLifetimeLoot> batch;
        final ScheduledExecutorService executor = womExecutor;
        synchronized (lifetimeLootLock)
        {
            lifetimeLootFlushTask = null;
            if (lifetimeLootStopping || lifetimeLootQueue.isEmpty() || !lifetimeLootUploadInFlight.compareAndSet(false, true))
            {
                return;
            }

            batch = new ArrayList<>(lifetimeLootQueue.subList(0, Math.min(lifetimeLootQueue.size(), LIFETIME_LOOT_BATCH_MAX_ENTRIES)));
        }
        submitLifetimeLootBatch(batch, error -> {
            lifetimeLootUploadInFlight.set(false);
            synchronized (lifetimeLootLock)
            {
                if (lifetimeLootStopping || womExecutor != executor) return;
                if (error == null)
                {
                    lifetimeLootQueue.subList(0, batch.size()).clear();
                    persistPendingLifetimeLoot();
                    if (!lifetimeLootQueue.isEmpty())
                    {
                        if (lifetimeLootFlushTask != null) lifetimeLootFlushTask.cancel(false);
                        lifetimeLootFlushTask = executor.schedule(this::flushLifetimeLootQueue, 0, TimeUnit.MILLISECONDS);
                    }
                }
                else
                {
                    log.warn("Lifetime Loot batch submission failed; retrying in one minute", error);
                    if (lifetimeLootFlushTask != null) lifetimeLootFlushTask.cancel(false);
                    lifetimeLootFlushTask = executor.schedule(
                        this::flushLifetimeLootQueue,
                        LIFETIME_LOOT_RETRY_MILLIS,
                        TimeUnit.MILLISECONDS
                    );
                }
            }
        });
    }

    private void submitLifetimeLootBatch(List<QueuedLifetimeLoot> batch, Consumer<Exception> onFinished)
    {
        final QueuedLifetimeLoot first = batch.get(0);
        final JsonArray entries = new JsonArray();
        for (QueuedLifetimeLoot queued : batch)
        {
            final PendingDrop drop = queued.getDrop();
            final JsonObject entry = new JsonObject();
            entry.addProperty("eventId", drop.getEventId());
            entry.addProperty("playerRsn", queued.getPlayerRsn());
            entry.addProperty("itemId", drop.getItemId());
            entry.addProperty("itemName", drop.getItemName());
            entry.addProperty("quantity", drop.getQuantity());
            entry.addProperty("unitValue", drop.getUnitValue());
            entry.addProperty("sourceName", queued.getSourceName());
            entry.addProperty("worldId", drop.getLocation().getWorldId());
            entry.addProperty("worldX", drop.getLocation().getX());
            entry.addProperty("worldY", drop.getLocation().getY());
            entry.addProperty("plane", drop.getLocation().getPlane());
            entry.addProperty("capturedAtUtc", drop.getCapturedAtUtc());
            entry.addProperty("seasonalWorld", queued.isSeasonalWorld());
            entries.add(entry);
        }

        final FormBody body = new FormBody.Builder()
            .add("source", "runelite_plugin")
            .add("entries", gson.toJson(entries))
            .build();
        final Request request = new Request.Builder()
            .url(first.getEndpoint())
            .header("Accept", "application/json")
            .post(body)
            .build();

        enqueueWebsiteRequest(request, (code, responseBody) -> {
            if (code < 200 || code >= 300)
            {
                onFinished.accept(new IOException("HTTP " + code + " from Lifetime Loot endpoint: " + responseBody));
                return;
            }
            final JsonObject acknowledgement = parseResponseJson(responseBody);
            if (!isLifetimeLootBatchAcknowledged(acknowledgement, batch.size()))
            {
                onFinished.accept(new IOException("Lifetime Loot endpoint did not acknowledge the complete batch."));
                return;
            }
            debugLog("Lifetime Loot batch outcome=batch entries={}", batch.size());
            onFinished.accept(null);
        }, onFinished);
    }

    private static boolean isLifetimeLootBatchAcknowledged(JsonObject response, int expectedEntries)
    {
        final JsonElement ok = response.get("ok");
        final JsonElement outcome = response.get("outcome");
        if (ok == null || !ok.isJsonPrimitive() || !ok.getAsJsonPrimitive().isBoolean() || !ok.getAsBoolean()
            || outcome == null || !outcome.isJsonPrimitive() || !outcome.getAsJsonPrimitive().isString()
            || !"batch".equals(outcome.getAsString())) return false;
        final int entries = lifetimeLootAcknowledgedCount(response, "entries", expectedEntries);
        final int recorded = lifetimeLootAcknowledgedCount(response, "recorded", expectedEntries);
        final int duplicates = lifetimeLootAcknowledgedCount(response, "duplicates", expectedEntries);
        final int ignored = lifetimeLootAcknowledgedCount(response, "ignored", expectedEntries);
        return entries == expectedEntries && recorded >= 0 && duplicates >= 0 && ignored >= 0
            && recorded + duplicates + ignored == expectedEntries;
    }

    private static int lifetimeLootAcknowledgedCount(JsonObject response, String key, int maximum)
    {
        final JsonElement value = response.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) return -1;
        try
        {
            final int count = value.getAsBigDecimal().intValueExact();
            return count >= 0 && count <= maximum ? count : -1;
        }
        catch (NumberFormatException | ArithmeticException error)
        {
            return -1;
        }
    }

    // Manual proof capture

    void submitBingoTileProof(BingoBoardCell cell)
    {
        if (!acceptProofInput(EventQueue.getCurrentEvent())) return;
        synchronized (this)
        {
            final PendingProof proof = pendingProof;
            if (proof != null)
            {
                if (!proofContextCurrent(proof)) pendingProof = null;
                else
                {
                    if (proof.retryable && cell != null && proof.cell.getTileId().equals(cell.getTileId())
                        && proof.cell.getVisitId().equals(cell.getVisitId()) && proofRetrySafe)
                    {
                        proof.retryable = false;
                        submitTileProof(proof.endpoint, proof.player, proof.cell, proof.item,
                            proof.eventId, proof.capturedAt, proof.image, proof.generation);
                    }
                    else notifier.notify("ParentsGuild: " + proofReceipt);
                    return;
                }
            }
        }
        if (cell == null || cleanText(cell.getTileId()).isEmpty())
        {
            notifier.notify("ParentsGuild: that bingo tile cannot accept proof.");
            return;
        }
        if (cell.isCompleted())
        {
            notifier.notify("ParentsGuild: that bingo tile is already complete.");
            return;
        }
        final String endpoint = resolveBingoProofEndpoint();
        if (!isConfiguredForSubmission(endpoint))
        {
            warnConfigIncomplete("ParentsGuild: set the website URL in plugin config.");
            return;
        }

        final BingoBoardItem selectedItem = selectProofItem(cell);
        if (selectedItem != null)
        {
            clientThread.invoke(() -> captureTileProof(endpoint, cell, selectedItem));
        }
    }

    private void captureTileProof(String endpoint, BingoBoardCell cell, BingoBoardItem selectedItem)
    {
        final String playerRsn = currentLocalPlayerName();
        if (client.getGameState() != GameState.LOGGED_IN || !canSubmitProofToTile(cell, playerRsn))
        {
            notifier.notify("ParentsGuild: that tile is no longer accepting proof.");
            return;
        }

        final String capturedAtUtc = CAPTURED_AT_FORMAT.format(Instant.now().truncatedTo(ChronoUnit.SECONDS));
        final String eventId = buildProofEventId(playerRsn, cell.getTileId(), capturedAtUtc);
        final long generation = gameAccountGeneration;
        showUiFeedback("Capturing proof: " + cell.getLabel());
        requestPrivacyAwareScreenshot((Image image) -> {
            try
            {
                if (image == null)
                {
                    log.warn("RuneLite did not supply a frame for bingo proof capture.");
                    return;
                }

                final byte[] screenshotBytes = toPngBytes(image);
                synchronized (this)
                {
                    if (generation != gameAccountGeneration || !endpoint.equals(resolveBingoProofEndpoint())
                        || !isGameAccount(playerRsn)) return;
                    if (proofRetrySafe)
                    {
                        if (pendingProof != null) return;
                        pendingProof = new PendingProof(generation, endpoint, playerRsn, cell,
                            selectedItem, eventId, capturedAtUtc, screenshotBytes);
                    }
                }
                submitTileProof(endpoint, playerRsn, cell, selectedItem, eventId, capturedAtUtc, screenshotBytes, generation);
            }
            catch (IOException ex)
            {
                log.warn("Failed to encode bingo proof screenshot", ex);
            }
        });
    }

    private BingoBoardItem selectProofItem(BingoBoardCell cell)
    {
        if (!"multi_item".equals(normalizeName(cell.getTileType())))
        {
            return new BingoBoardItem(0, "");
        }
        final List<BingoBoardItem> items = cell.getMultiItems();
        if (items == null || items.isEmpty())
        {
            notifier.notify("ParentsGuild: this multi item tile has no selectable items.");
            return null;
        }
        if (items.size() == 1)
        {
            return items.get(0);
        }

        final Object selected = JOptionPane.showInputDialog(
            dialogParent(),
            ParentsGuildUi.dialogMessage("Item being submitted"),
            "Submit game proof",
            JOptionPane.PLAIN_MESSAGE,
            null,
            items.toArray(),
            items.get(0)
        );
        return selected instanceof BingoBoardItem ? (BingoBoardItem) selected : null;
    }

    private synchronized void submitTileProof(String endpoint, String playerRsn, BingoBoardCell cell, BingoBoardItem selectedItem, String eventId, String capturedAtUtc, byte[] screenshotBytes, long proofGeneration)
    {
        if (proofGeneration != gameAccountGeneration || !isGameAccount(playerRsn)
            || !endpoint.equals(resolveBingoProofEndpoint())) return;
        final PendingProof retained = pendingProof;
        // A timed-out request may already have advanced the board. The server's
        // advertised idempotency scope, not the new landing, governs its replay.
        if (!(retained != null && retained.eventId.equals(eventId) && proofContextCurrent(retained))
            && !canSubmitProofToTile(cell, playerRsn))
        {
            return;
        }
        final MultipartBody.Builder bodyBuilder = new MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("source", "runelite_plugin")
            .addFormDataPart("eventId", eventId)
            .addFormDataPart("playerRsn", playerRsn)
            .addFormDataPart("tileId", cell.getTileId())
            .addFormDataPart("capturedAtUtc", capturedAtUtc);
        if (cell.isChutesLadders())
        {
            bodyBuilder.addFormDataPart("visitId", cell.getVisitId());
        }
        if (selectedItem != null && selectedItem.getItemId() > 0)
        {
            bodyBuilder
                .addFormDataPart("itemId", Integer.toString(selectedItem.getItemId()))
                .addFormDataPart("itemName", selectedItem.getItemName());
        }
        final MultipartBody body = bodyBuilder
            .addFormDataPart("proof", "parentsguild-bingo-proof.png", RequestBody.create(PNG, screenshotBytes))
            .build();

        final Request request = new Request.Builder()
            .url(endpoint)
            .header("Accept", "application/json")
            .post(body)
            .build();

        setProofReceipt("Uploading proof...", eventId, proofGeneration, endpoint, false, false);
        okHttpClient.newCall(request).enqueue(new Callback()
        {
            @Override
            public void onFailure(Call call, IOException e)
            {
                log.warn("Bingo proof submission failed", e);
                setProofReceipt("Proof receipt unknown (upload failed).", eventId, proofGeneration, endpoint,
                    ambiguousProofTimeout(e), true);
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException
            {
                try (Response httpResponse = response)
                {
                    final String responseBody = httpResponse.body() != null ? httpResponse.body().string() : "";
                    if (proofGeneration != gameAccountGeneration || !endpoint.equals(resolveBingoProofEndpoint())) return;
                    if (!httpResponse.isSuccessful())
                    {
                        setProofReceipt("Proof rejected: HTTP " + httpResponse.code(), eventId, proofGeneration, endpoint, false, true);
                        log.warn("Bingo proof endpoint returned HTTP {}: {}", httpResponse.code(), responseBody);
                        notifier.notify("ParentsGuild: bingo proof upload failed.");
                        return;
                    }

                    final JsonObject responseJson = parseResponseJson(responseBody);
                    final String outcome = jsonString(responseJson, "outcome");
                    final String proofMessage = proofSubmissionMessage(outcome,
                        jsonString(responseJson, "status"), firstNonBlank(jsonString(responseJson, "tileLabel"), cell.getLabel()));
                    if (!proofMessage.isEmpty())
                    {
                        setProofReceipt(proofMessage, eventId, proofGeneration, endpoint, false, true);
                        showUiFeedback(proofMessage.replaceFirst("^ParentsGuild: ", ""));
                        if (!queueBingoActionBoardPatch(responseJson, playerRsn))
                        {
                            requestBingoStatusRefresh(true);
                            requestBingoBoardRefresh(true);
                        }
                        return;
                    }

                    if ("no_match".equals(outcome))
                    {
                        setProofReceipt("Proof not submitted (no match).", eventId, proofGeneration, endpoint, false, true);
                        final String reason = jsonString(responseJson, "reason");
                        debugLog("Quiet bingo proof outcome=no_match tile={} reason={} response={}", cell.getLabel(), reason, responseBody);
                        notifier.notify("ParentsGuild: proof was not submitted" + (reason.isEmpty() ? "." : ": " + reason));
                        if (!queueBingoActionBoardPatch(responseJson, playerRsn))
                        {
                            requestBingoBoardRefresh(true);
                        }
                        return;
                    }

                    log.warn("Unexpected bingo proof response: {}", responseBody);
                    setProofReceipt("Proof receipt unknown (unexpected response).", eventId, proofGeneration, endpoint, false, true);
                }
                catch (IOException ex)
                {
                    setProofReceipt("Proof receipt unknown (response interrupted).", eventId, proofGeneration, endpoint,
                        ambiguousProofTimeout(ex), true);
                }
                catch (RuntimeException ex)
                {
                    setProofReceipt("Proof receipt unknown (invalid response).", eventId, proofGeneration, endpoint, false, true);
                }
            }
        });
    }

    // Screenshot privacy

    static boolean ambiguousProofTimeout(IOException error)
    {
        return error instanceof java.net.SocketTimeoutException
            || (error instanceof java.io.InterruptedIOException && "timeout".equalsIgnoreCase(error.getMessage()));
    }

    private boolean proofContextCurrent(PendingProof proof)
    {
        return proof.generation == gameAccountGeneration && isGameAccount(proof.player)
            && proof.endpoint.equals(resolveBingoProofEndpoint());
    }

    private synchronized void setProofReceipt(String message, String eventId, long generation,
        String endpoint, boolean timeout, boolean finished)
    {
        if (generation != gameAccountGeneration || !endpoint.equals(resolveBingoProofEndpoint())) return;
        final PendingProof proof = pendingProof;
        if (proof != null && proof.eventId.equals(eventId))
        {
            if (finished && timeout && proofRetrySafe && proofContextCurrent(proof))
            {
                proof.retryable = true;
                message = "Proof receipt unknown (timeout). Use Refresh / Retry or the same proof control to retry this capture.";
            }
            else if (finished) pendingProof = null;
        }
        proofReceipt = message;
        updateBingoBoardPopup();
        pushPanelState();
    }

    private static boolean acceptProofInput(AWTEvent event)
    {
        if (!(event instanceof MouseEvent)) return true;
        final MouseEvent mouse = (MouseEvent) event;
        return mouse.getClickCount() <= 1 && SwingUtilities.isLeftMouseButton(mouse);
    }

    private static String proofSubmissionMessage(String outcome, String status, String label)
    {
        if (!"approved".equals(outcome) && !"submitted".equals(outcome)) return "";
        if ("denied".equals(status)) return "ParentsGuild: proof for \"" + label + "\" was denied.";
        if ("approved".equals(outcome) || "approved".equals(status)) return "ParentsGuild: proof approved for \"" + label + "\".";
        if ("submitted".equals(outcome)) return "ParentsGuild: proof submitted for \"" + label + "\". Pending host approval.";
        return "";
    }

    private void requestPrivacyAwareScreenshot(Consumer<Image> consumer)
    {
        clientThread.invoke(() -> {
            final boolean hideChat = config.redactChatboxProofScreenshots();
            final boolean chatHidden = hideWidget(hideChat, InterfaceID.Chatbox.UNIVERSE);
            final boolean pmsHidden = hideWidget(hideChat, InterfaceID.ChatBoth.UNIVERSE);
            drawManager.requestNextFrameListener((Image image) -> {
                try
                {
                    consumer.accept(image);
                }
                finally
                {
                    unhideWidget(chatHidden, InterfaceID.Chatbox.UNIVERSE);
                    unhideWidget(pmsHidden, InterfaceID.ChatBoth.UNIVERSE);
                }
            });
        });
    }

    private boolean hideWidget(boolean shouldHide, int componentId)
    {
        if (!shouldHide)
        {
            return false;
        }

        final Widget widget = client.getWidget(componentId);
        if (widget == null || widget.isHidden())
        {
            return false;
        }

        widget.setHidden(true);
        return true;
    }

    private void unhideWidget(boolean shouldUnhide, int componentId)
    {
        if (!shouldUnhide)
        {
            return;
        }

        clientThread.invoke(() -> {
            final Widget widget = client.getWidget(componentId);
            if (widget != null)
            {
                widget.setHidden(false);
            }
        });
    }

    // HTTP and configuration helpers

    private void enqueueWebsiteRequest(Request request, BiConsumer<Integer, String> onResponse, Consumer<Exception> onFailure)
    {
        final ScheduledExecutorService owner = womExecutor;
        if (owner == null || owner.isShutdown()) return;
        okHttpClient.newCall(request).enqueue(new Callback()
        {
            private void deliver(Runnable result)
            {
                if (owner == null || owner != womExecutor || owner.isShutdown()) return;
                try { owner.execute(() -> { if (owner == womExecutor && !owner.isShutdown()) result.run(); }); }
                catch (RejectedExecutionException ignored) { /* Plugin stopped while the response arrived. */ }
            }

            @Override
            public void onFailure(Call call, IOException error)
            {
                deliver(() -> onFailure.accept(error));
            }

            @Override
            public void onResponse(Call call, Response response)
            {
                try (Response closed = response)
                {
                    final String body = closed.body() == null ? "" : closed.body().string();
                    final int code = closed.code();
                    deliver(() -> {
                        try { onResponse.accept(code, body); }
                        catch (Exception error) { onFailure.accept(error); }
                    });
                }
                catch (IOException error) { onFailure(call, error); }
            }
        });
    }

    private void postJsonObjectAsync(String url, JsonObject payload, Consumer<JsonObject> onSuccess, Consumer<Exception> onFailure)
    {
        final Request request = new Request.Builder().url(url).header("Accept", "application/json")
            .post(RequestBody.create(JSON, gson.toJson(payload))).build();
        enqueueWebsiteRequest(request, (code, body) -> {
            final JsonObject result = parseResponseJson(body);
            if (code < 200 || code >= 300)
            {
                onFailure.accept(new IOException(firstNonBlank(jsonString(result, "error"), "HTTP " + code)));
                return;
            }
            onSuccess.accept(result);
        }, onFailure);
    }

    private JsonObject getJsonObject(String url) throws IOException
    {
        final JsonElement element = getJsonElement(url);
        return element != null && element.isJsonObject() ? element.getAsJsonObject() : new JsonObject();
    }

    private JsonElement getJsonElement(String url) throws IOException
    {
        final Request request = new Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .build();

        try (Response response = okHttpClient.newCall(request).execute())
        {
            final String responseBody = response.body() != null ? response.body().string() : "";
            if (!response.isSuccessful())
            {
                throw new IOException("HTTP " + response.code() + " for " + url + ": " + responseBody);
            }

            try
            {
                return gson.fromJson(responseBody, JsonElement.class);
            }
            catch (RuntimeException ex)
            {
                throw new IOException("Invalid JSON from " + url, ex);
            }
        }
    }

    private static boolean isConfiguredForSubmission(String endpoint)
    {
        return !endpoint.isEmpty();
    }

    private void warnConfigIncomplete(String message)
    {
        final long now = System.currentTimeMillis();
        if ((now - lastConfigWarningAtMillis) < CONFIG_WARNING_COOLDOWN_MILLIS)
        {
            return;
        }

        lastConfigWarningAtMillis = now;
        notifier.notify(message);
    }

    private int canonicalItemId(int itemId)
    {
        try
        {
            return itemManager.canonicalize(itemId);
        }
        catch (RuntimeException ex)
        {
            debugLog("Falling back to raw item id {} because canonicalization failed: {}", itemId, ex.getMessage());
            return itemId;
        }
    }

    private void purgeExpiredRecentDropEvents()
    {
        final long cutoff = System.currentTimeMillis() - RECENT_EVENT_TTL_MILLIS;
        recentDropEventIds.entrySet().removeIf((entry) -> entry.getValue() < cutoff);
    }

    private void purgeExpiredSubmissionNotifications()
    {
        final long cutoff = System.currentTimeMillis() - TimeUnit.HOURS.toMillis(2);
        seenSubmissionNotificationIds.entrySet().removeIf((entry) -> entry.getValue() < cutoff);
    }

    private void purgeExpiredCompletionNotifications()
    {
        final long cutoff = System.currentTimeMillis() - TimeUnit.HOURS.toMillis(2);
        seenCompletionNotificationIds.entrySet().removeIf((entry) -> entry.getValue() < cutoff);
    }

    private String resolveBingoDropEndpoint()
    {
        final String base = resolveEndpointBase(config.websiteBaseUrl());
        return base.isEmpty() ? "" : base + "/api/integrations/bingo-drop.php";
    }

    private String resolveLifetimeLootEndpoint()
    {
        final String base = resolveEndpointBase(config.websiteBaseUrl());
        return base.isEmpty() ? "" : base + "/api/integrations/lifetime-loot.php";
    }

    private String resolveBingoProofEndpoint()
    {
        final String base = resolveEndpointBase(config.websiteBaseUrl());
        return base.isEmpty() ? "" : base + "/api/integrations/bingo-proof.php";
    }

    private String resolveBingoMetricEndpoint()
    {
        final String base = resolveEndpointBase(config.websiteBaseUrl());
        return base.isEmpty() ? "" : base + "/api/integrations/bingo-metric.php";
    }

    private String resolveBingoStatusEndpoint()
    {
        final String base = resolveEndpointBase(config.websiteBaseUrl());
        return base.isEmpty() ? "" : base + "/api/integrations/bingo-status.php";
    }

    private String resolveBingoBoardEndpoint()
    {
        final String base = resolveEndpointBase(config.websiteBaseUrl());
        return base.isEmpty() ? "" : base + "/api/integrations/bingo-board.php";
    }

    private String resolvePluginSyncEndpoint()
    {
        final String base = resolveEndpointBase(config.websiteBaseUrl());
        return base.isEmpty() ? "" : base + "/api/integrations/plugin-sync.php";
    }

    private String resolveClanPanelEndpoint()
    {
        final String base = resolveEndpointBase(config.websiteBaseUrl());
        return base.isEmpty() ? "" : base + "/api/integrations/clan-panel.php";
    }

    private String resolvePluginLocationHeartbeatEndpoint()
    {
        final String base = resolveEndpointBase(config.websiteBaseUrl());
        return base.isEmpty() ? "" : base + "/api/integrations/plugin-location.php";
    }

    private String resolvePluginLocationSettingsEndpoint()
    {
        final String base = resolveEndpointBase(config.websiteBaseUrl());
        return base.isEmpty() ? "" : base + "/api/integrations/plugin-location-settings.php";
    }

    private String resolveAttendanceSubmissionEndpoint()
    {
        final String base = resolveEndpointBase(config.websiteBaseUrl());
        return base.isEmpty() ? "" : base + "/api/integrations/attendance-submission.php";
    }

    private String resolvePluginPairingEndpoint()
    {
        final String base = resolveEndpointBase(config.websiteBaseUrl());
        return base.isEmpty() ? "" : base + "/api/integrations/plugin-pairing.php";
    }

    private String resolveClanChatRelayEndpoint()
    {
        final String base = resolveEndpointBase(config.websiteBaseUrl());
        return base.isEmpty() ? "" : base + "/api/integrations/clan-chat.php";
    }

    private String resolveClanRankIconEndpoint(String rankName)
    {
        final String base = resolveEndpointBase(config.websiteBaseUrl());
        return base.isEmpty() || rankName.isEmpty()
            ? ""
            : base + "/api/integrations/clan-rank-icon.php?rank=" + urlEncode(rankName);
    }

    void loadProfileRankIcon(String rankName, Consumer<BufferedImage> callback)
    {
        final String cleanedRankName = cleanText(rankName);
        if (cleanedRankName.isEmpty() || "-".equals(cleanedRankName) || callback == null)
        {
            return;
        }

        final ScheduledExecutorService owner = womExecutor;
        if (owner == null || owner.isShutdown())
        {
            return;
        }
        final String endpoint = resolveClanRankIconEndpoint(cleanedRankName);
        if (endpoint.isEmpty()) return;

        try
        {
            owner.execute(() -> {
                if (owner != womExecutor || owner.isShutdown()) return;
                final BufferedImage image = loadRemoteImage(endpoint);
                SwingUtilities.invokeLater(() -> {
                    if (owner == womExecutor && !owner.isShutdown()) callback.accept(image);
                });
            });
        }
        catch (RejectedExecutionException ignored)
        {
            // The plugin may stop between checking the executor and submitting the task.
        }
    }

    private void requestWomPlayerUpdate(String playerRsn)
    {
        if (womExecutor == null)
        {
            return;
        }

        final String cleanedRsn = cleanText(playerRsn);
        if (cleanedRsn.isEmpty())
        {
            return;
        }

        womExecutor.execute(() -> {
            final String url = WISE_OLD_MAN_PLAYER_API + urlEncode(cleanedRsn).replace("+", "%20");
            final Request request = new Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .post(RequestBody.create(JSON, "{}"))
                .build();
            enqueueWebsiteRequest(request, (code, body) -> {
                if (code < 200 || code >= 300)
                {
                    log.warn("WOM player update failed for {} with HTTP {}: {}", cleanedRsn, code, body);
                    return;
                }
                debugLog("WOM player update triggered for {}", cleanedRsn);
            }, ex -> {
                log.warn("Failed to trigger WOM player update for {}", cleanedRsn, ex);
            });
        });
    }

    // Clan panel payload parsing

    private WomPanelState fetchClanPanelState(String playerRsn, WomPanelState previousState) throws IOException
    {
        final String cleanedRsn = cleanText(playerRsn);
        if (cleanedRsn.isEmpty())
        {
            return WomPanelState.message("Log in to load clan panel.", "RuneLite has not provided an account name.");
        }

        final String endpoint = resolveClanPanelEndpoint();
        if (endpoint.isEmpty())
        {
            return WomPanelState.message("Set the website base URL.", "The plugin loads cached clan panel data from the ParentsGuild website.");
        }

        final String normalizedRsn = normalizeName(cleanedRsn);
        final String cachedRevision = normalizedRsn.equals(clanPanelRevisionOwner) ? clanPanelRevision : "";
        final String url = endpoint
            + "?playerRsn=" + URLEncoder.encode(cleanedRsn, StandardCharsets.UTF_8.toString())
            + (cachedRevision.isEmpty() ? "" : "&panelRevision=" + URLEncoder.encode(cachedRevision, StandardCharsets.UTF_8.toString()));
        final JsonObject payload = getJsonObject(url);
        applyClanPanelRefreshInterval(payload);
        if (!jsonBoolean(payload, "matched"))
        {
            attendanceRosterNames = Collections.emptyMap();
            return WomPanelState.message("Clan panel unavailable.", "This account is not on the active ParentsGuild roster.");
        }
        if (jsonBoolean(payload, "unchanged"))
        {
            return previousState.withLoading(false, previousState.statusMessage);
        }

        final String receivedRevision = cleanText(jsonString(payload, "panelRevision"));
        if (receivedRevision.matches("[a-f0-9]{40}"))
        {
            clanPanelRevision = receivedRevision;
            clanPanelRevisionOwner = normalizedRsn;
        }

        updateAttendanceRoster(jsonArray(payload, "attendanceRoster"));
        final ClanProfileState profile = parseClanProfileState(jsonObject(payload, "profile"), cleanedRsn);
        final BingoPanelState bingo = parseBingoPanelState(jsonObject(payload, "bingo"));
        final WomEventsPayload womEvents = parseWomEventsPayload(jsonObject(payload, "womEvents"));
        final AnnouncementState announcement = parseAnnouncementState(jsonObject(payload, "announcements"));
        final QuickLinksState quickLinks = parseQuickLinksState(jsonObject(payload, "quickLinks"));
        final List<UpcomingEventState> upcomingEvents = parseUpcomingEvents(jsonArray(payload, "upcomingEvents"));
        final List<CompetitionView> competitions = womEvents.getCompetitions();
        final String statusMessage = competitions.isEmpty()
            ? "No active WOM events."
            : competitions.size() + " active WOM event" + (competitions.size() == 1 ? "" : "s") + ".";
        final String detail = womEvents.getDetailMessage().isEmpty()
            ? "Last updated " + formatDisplayDateTime(Instant.now())
            : womEvents.getDetailMessage();

        return new WomPanelState(false, statusMessage, detail, profile, bingo, announcement, quickLinks, upcomingEvents, competitions);
    }

    private void applyClanPanelRefreshInterval(JsonObject payload)
    {
        if (payload == null || !payload.has("panelRefreshSeconds"))
        {
            return;
        }

        final int configuredInterval = Math.max(30, Math.min(3600, jsonInt(payload, "panelRefreshSeconds")));
        if (configuredInterval != clanPanelRefreshSeconds)
        {
            clanPanelRefreshSeconds = configuredInterval;
            rescheduleWomRefresh();
        }
    }

    private ClanProfileState parseClanProfileState(JsonObject profile, String fallbackRsn)
    {
        return new ClanProfileState(
            true,
            "",
            jsonString(profile, "memberId"),
            firstNonBlank(jsonString(profile, "rsn"), fallbackRsn),
            firstNonBlank(jsonString(profile, "displayRank"), "Squire"),
            firstNonBlank(jsonString(profile, "computedRank"), "Squire"),
            jsonString(profile, "selectedRank"),
            Math.max(0, jsonInt(profile, "combinedPoints")),
            Math.max(0, jsonInt(profile, "participationPoints")),
            firstNonBlank(jsonString(profile, "nextRank"), "Max rank"),
            Math.max(0, jsonInt(profile, "pointsUntilNextRank")),
            Math.max(0, jsonInt(profile, "totalLevel")),
            Math.max(0D, jsonDouble(profile, "overallXp")),
            jsonString(profile, "joinDate"),
            Math.max(0, jsonInt(profile, "seniorityPoints")),
            Math.max(0, jsonInt(profile, "botwWins")),
            Math.max(0, jsonInt(profile, "sotwWins"))
        );
    }

    private BingoPanelState parseBingoPanelState(JsonObject bingo)
    {
        final List<String> teamMembers = new ArrayList<>();
        for (JsonElement element : jsonArray(bingo, "teamMembers"))
        {
            final String value = element.isJsonPrimitive() ? cleanText(element.getAsString()) : "";
            if (!value.isEmpty())
            {
                teamMembers.add(value);
            }
        }

        final List<BingoActivityState> activity = new ArrayList<>();
        for (JsonElement element : jsonArray(bingo, "recentActivity"))
        {
            if (!element.isJsonObject())
            {
                continue;
            }
            final JsonObject object = element.getAsJsonObject();
            activity.add(new BingoActivityState(
                jsonString(object, "type"),
                jsonString(object, "label"),
                jsonString(object, "createdAtUtc")
            ));
        }

        return new BingoPanelState(
            jsonBoolean(bingo, "active"),
            jsonBoolean(bingo, "matched"),
            jsonString(bingo, "bingoName"),
            jsonString(bingo, "teamName"),
            teamMembers,
            Math.max(0, jsonInt(bingo, "completedTiles")),
            Math.max(0, jsonInt(bingo, "pendingTiles")),
            Math.max(0, jsonInt(bingo, "remainingTiles")),
            activity
        );
    }

    private WomEventsPayload parseWomEventsPayload(JsonObject womEvents)
    {
        final List<CompetitionView> competitions = new ArrayList<>();
        for (JsonElement element : jsonArray(womEvents, "events"))
        {
            if (!element.isJsonObject())
            {
                continue;
            }
            final JsonObject object = element.getAsJsonObject();
            final Instant startsAt = jsonInstant(object, "startsAtUtc");
            final Instant endsAt = jsonInstant(object, "endsAtUtc");
            if (startsAt == null || endsAt == null)
            {
                continue;
            }

            final List<LeaderboardEntry> leaderboard = parseLeaderboardEntries(jsonArray(object, "leaderboard"));
            final LeaderboardEntry localPlayerEntry = parseLeaderboardEntry(jsonObject(object, "localPlayerEntry"));
            final int limit = Math.max(3, config.womLeaderboardSize());
            final List<LeaderboardEntry> visibleLeaderboard = new ArrayList<>();
            for (LeaderboardEntry entry : leaderboard)
            {
                if (visibleLeaderboard.size() < limit)
                {
                    visibleLeaderboard.add(entry);
                }
            }
            if (localPlayerEntry != null && visibleLeaderboard.stream().noneMatch(entry -> entry.getRank() == localPlayerEntry.getRank()))
            {
                visibleLeaderboard.add(localPlayerEntry);
            }

            competitions.add(new CompetitionView(
                jsonInt(object, "id"),
                jsonString(object, "title"),
                jsonString(object, "metric"),
                startsAt,
                endsAt,
                firstNonBlank(jsonString(object, "timeRemainingText"), describeTimeRemaining(Instant.now(), endsAt)),
                visibleLeaderboard,
                localPlayerEntry,
                Math.max(0D, jsonDouble(object, "gapToNext"))
            ));
        }

        final String lastRefreshedAt = jsonString(womEvents, "lastRefreshedAtUtc");
        final Instant lastRefreshedInstant = parseServerUtcInstant(lastRefreshedAt);
        final String lastRefreshedDisplay = lastRefreshedInstant == null ? lastRefreshedAt : formatDisplayDateTime(lastRefreshedInstant);
        final String detail = firstNonBlank(
            jsonBoolean(womEvents, "stale") && !lastRefreshedDisplay.isEmpty() ? "Cached WOM data is stale. Last refreshed " + lastRefreshedDisplay : "",
            !lastRefreshedDisplay.isEmpty() ? "WOM cache refreshed " + lastRefreshedDisplay : ""
        );
        return new WomEventsPayload(
            jsonString(womEvents, "status"),
            lastRefreshedAt,
            jsonBoolean(womEvents, "stale"),
            detail,
            competitions
        );
    }

    private List<LeaderboardEntry> parseLeaderboardEntries(JsonArray rows)
    {
        final List<LeaderboardEntry> entries = new ArrayList<>();
        for (JsonElement element : rows)
        {
            if (element.isJsonObject())
            {
                final LeaderboardEntry entry = parseLeaderboardEntry(element.getAsJsonObject());
                if (entry != null)
                {
                    entries.add(entry);
                }
            }
        }
        return entries;
    }

    private LeaderboardEntry parseLeaderboardEntry(JsonObject row)
    {
        final String displayName = jsonString(row, "displayName");
        if (displayName.isEmpty())
        {
            return null;
        }
        return new LeaderboardEntry(
            Math.max(0, jsonInt(row, "rank")),
            displayName,
            jsonDouble(row, "gained"),
            jsonDouble(row, "start"),
            jsonDouble(row, "end"),
            jsonBoolean(row, "localPlayer")
        );
    }

    private AnnouncementState parseAnnouncementState(JsonObject announcement)
    {
        return new AnnouncementState(
            jsonString(announcement, "message"),
            jsonString(announcement, "updatedAtUtc")
        );
    }

    private QuickLinksState parseQuickLinksState(JsonObject links)
    {
        return new QuickLinksState(
            jsonString(links, "discordInviteCode"),
            Math.max(0, jsonInt(links, "womGroupId"))
        );
    }

    private List<UpcomingEventState> parseUpcomingEvents(JsonArray events)
    {
        final List<UpcomingEventState> results = new ArrayList<>();
        for (JsonElement element : events)
        {
            if (!element.isJsonObject())
            {
                continue;
            }
            final JsonObject object = element.getAsJsonObject();
            final String title = jsonString(object, "title");
            if (title.isEmpty())
            {
                continue;
            }
            results.add(new UpcomingEventState(
                title,
                jsonString(object, "type"),
                jsonString(object, "startsAtUtc"),
                jsonString(object, "endsAtUtc"),
                jsonString(object, "eventDate"),
                jsonString(object, "source"),
                Math.max(0, jsonInt(object, "womCompetitionId")),
                jsonString(object, "description"),
                jsonString(object, "location"),
                jsonString(object, "status"),
                Math.max(0, jsonInt(object, "interestedCount")),
                jsonBoolean(object, "isRecurring"),
                jsonInt(object, "recurrenceFrequency")
            ));
        }
        return results;
    }

    private void updateAttendanceRoster(JsonArray roster)
    {
        final Map<String, String> nextRoster = new LinkedHashMap<>();
        for (JsonElement element : roster)
        {
            final String rsn = cleanText(element.getAsString());
            final String normalized = normalizeName(rsn);
            if (!normalized.isEmpty())
            {
                nextRoster.put(normalized, rsn);
            }
        }
        attendanceRosterNames = nextRoster.isEmpty() ? Collections.emptyMap() : Collections.unmodifiableMap(nextRoster);
    }

    // URL helpers

    private static String resolveEndpointBase(String baseUrl)
    {
        final String trimmed = baseUrl == null ? "" : baseUrl.trim();
        if (trimmed.isEmpty())
        {
            return "";
        }

        String normalized = trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
        if (!normalized.startsWith("http://") && !normalized.startsWith("https://"))
        {
            return "";
        }
        if (normalized.startsWith("http://") && !isLocalHttpBase(normalized))
        {
            normalized = "https://" + normalized.substring("http://".length());
        }
        return normalized;
    }

    private static String urlEncode(String value)
    {
        try
        {
            return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8.toString());
        }
        catch (IOException ex)
        {
            return value == null ? "" : value;
        }
    }

    private static boolean isLocalHttpBase(String normalizedBaseUrl)
    {
        final String lower = normalizedBaseUrl.toLowerCase(Locale.US);
        return lower.startsWith("http://localhost")
            || lower.startsWith("http://127.")
            || lower.startsWith("http://10.")
            || lower.startsWith("http://172.16.")
            || lower.startsWith("http://172.17.")
            || lower.startsWith("http://172.18.")
            || lower.startsWith("http://172.19.")
            || lower.startsWith("http://172.20.")
            || lower.startsWith("http://172.21.")
            || lower.startsWith("http://172.22.")
            || lower.startsWith("http://172.23.")
            || lower.startsWith("http://172.24.")
            || lower.startsWith("http://172.25.")
            || lower.startsWith("http://172.26.")
            || lower.startsWith("http://172.27.")
            || lower.startsWith("http://172.28.")
            || lower.startsWith("http://172.29.")
            || lower.startsWith("http://172.30.")
            || lower.startsWith("http://172.31.")
            || lower.startsWith("http://192.168.");
    }

    // Bingo payload parsing

    private BingoOverlayState fetchBingoOverlayState(String endpoint, String playerRsn) throws IOException
    {
        final String url = endpoint + "?playerRsn=" + URLEncoder.encode(playerRsn, StandardCharsets.UTF_8.toString());
        final Request request = new Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .build();

        try (Response response = okHttpClient.newCall(request).execute())
        {
            final String responseBody = response.body() != null ? response.body().string() : "";
            if (!response.isSuccessful())
            {
                throw new IOException("HTTP " + response.code() + " for " + endpoint + ": " + responseBody);
            }

            final JsonObject payload = parseResponseJson(responseBody);
            if (!jsonBoolean(payload, "active") || !jsonBoolean(payload, "matched"))
            {
                return BingoOverlayState.hidden();
            }

            final String bingoName = jsonString(payload, "bingoName");
            final String teamName = jsonString(payload, "teamName");
            final String timeText = jsonString(payload, "overlayDateTime");
            if (bingoName.isEmpty() || teamName.isEmpty() || timeText.isEmpty())
            {
                return BingoOverlayState.hidden();
            }

            handleSubmissionNotifications(jsonArray(payload, "submissionNotifications"), playerRsn);
            handleCompletionNotifications(jsonArray(payload, "completionNotifications"), playerRsn);
            return new BingoOverlayState(true, bingoName, teamName, timeText, Collections.emptyList());
        }
    }

    private void handleSubmissionNotifications(JsonArray notifications, String playerRsn)
    {
        if (notifications == null || notifications.size() == 0)
        {
            return;
        }

        purgeExpiredSubmissionNotifications();
        for (JsonElement element : notifications)
        {
            if (!element.isJsonObject())
            {
                continue;
            }

            final JsonObject notification = element.getAsJsonObject();
            final String id = jsonString(notification, "id");
            if (id.isEmpty() || seenSubmissionNotificationIds.putIfAbsent(id, System.currentTimeMillis()) != null)
            {
                continue;
            }

            final Instant createdAt = parseServerUtcInstant(jsonString(notification, "createdAtUtc"));
            if (createdAt != null && createdAt.isBefore(pluginStartedAt.minusSeconds(5)))
            {
                continue;
            }

            final String bingoName = firstNonBlank(jsonString(notification, "bingoName"), "Bingo");
            final String teamName = firstNonBlank(jsonString(notification, "teamName"), "Team");
            final String tileLabel = firstNonBlank(jsonString(notification, "tileLabel"), "tile");
            final String submittedBy = firstNonBlank(jsonString(notification, "submittedByLabel"), "A teammate");
            if (sameNormalizedName(firstNonBlank(jsonString(notification, "submittedByRsn"), submittedBy), playerRsn))
            {
                continue;
            }

            sendGameMessage("ParentsGuild: " + submittedBy + " submitted \"" + tileLabel + "\" for " + teamName + " in " + bingoName + ". Pending host approval.");
        }
    }

    private void handleCompletionNotifications(JsonArray notifications, String playerRsn)
    {
        if (notifications == null || notifications.size() == 0)
        {
            return;
        }

        purgeExpiredCompletionNotifications();
        for (JsonElement element : notifications)
        {
            if (!element.isJsonObject())
            {
                continue;
            }

            final JsonObject notification = element.getAsJsonObject();
            final String id = jsonString(notification, "id");
            if (id.isEmpty() || seenCompletionNotificationIds.putIfAbsent(id, System.currentTimeMillis()) != null)
            {
                continue;
            }

            final Instant createdAt = parseServerUtcInstant(jsonString(notification, "createdAtUtc"));
            if (createdAt != null && createdAt.isBefore(pluginStartedAt.minusSeconds(5)))
            {
                continue;
            }

            final String bingoName = firstNonBlank(jsonString(notification, "bingoName"), "Bingo");
            final String teamName = firstNonBlank(jsonString(notification, "teamName"), "Team");
            final String tileLabel = firstNonBlank(jsonString(notification, "tileLabel"), "tile");
            final String completedBy = jsonString(notification, "completedByLabel");
            if (sameNormalizedName(firstNonBlank(jsonString(notification, "completedByRsn"), completedBy), playerRsn))
            {
                continue;
            }

            final String suffix = completedBy.isEmpty() ? "" : " by " + completedBy;
            sendGameMessage("ParentsGuild: " + bingoName + " - " + teamName + " completed \"" + tileLabel + "\"" + suffix + ".");
        }
    }

    private JsonObject fetchBingoBoardPayload(String endpoint, String playerRsn) throws IOException
    {
        final String url = endpoint + (endpoint.contains("?") ? "&" : "?") + "playerRsn=" + URLEncoder.encode(playerRsn, StandardCharsets.UTF_8.toString());
        final Request request = new Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .build();

        try (Response response = okHttpClient.newCall(request).execute())
        {
            final String responseBody = response.body() != null ? response.body().string() : "";
            if (!response.isSuccessful())
            {
                throw new IOException("HTTP " + response.code() + " for " + endpoint + ": " + responseBody);
            }

            return parseResponseJson(responseBody);
        }
    }

    private BingoBoardState parseBingoBoardPayload(JsonObject payload, String playerRsn, String endpoint)
    {
        if (payload.has("ok") && !jsonBoolean(payload, "ok"))
        {
            return bingoBoardState;
        }
        final String receivedBoardRevision = cleanText(jsonString(payload, "boardRevision"));
        if (receivedBoardRevision.matches("[a-f0-9]{40}"))
        {
            bingoBoardRevision = receivedBoardRevision;
        }
        final String receivedNotificationRevision = cleanText(jsonString(payload, "notificationRevision"));
        if (receivedNotificationRevision.matches("[a-f0-9]{40}"))
        {
            bingoNotificationRevision = receivedNotificationRevision;
        }

        if (jsonBoolean(payload, "unchanged") && !payload.has("team") && !bingoBoardCachedPayload.isEmpty()
            && (!payload.has("active") || jsonBoolean(payload, "active"))
            && (!payload.has("matched") || jsonBoolean(payload, "matched")))
        {
            final JsonObject merged = parseResponseJson(bingoBoardCachedPayload);
            if (!payload.has("gameType") || gameType(payload).equals(gameType(merged)))
            {
                for (Map.Entry<String, JsonElement> field : payload.entrySet())
                {
                    merged.add(field.getKey(), field.getValue());
                }
                payload = merged;
            }
        }
        if (!payload.has("active") || !payload.has("matched"))
        {
            return bingoBoardState;
        }
        if (!jsonBoolean(payload, "active") || !jsonBoolean(payload, "matched"))
        {
            bingoBoardCachedPayload = "";
            bingoBoardRevision = "";
            bingoNotificationRevision = "";
            bingoOverlayState = BingoOverlayState.hidden();
            return BingoBoardState.hidden();
        }

        final String gameType = gameType(payload);
        final boolean chutesLadders = "chutes_ladders".equals(gameType);
        final JsonObject team = jsonObject(payload, "team");
        final JsonObject boardRace = jsonObject(payload, "chutesLadders");
        final JsonObject teamRace = jsonObject(team, "chutesLadders");
        final JsonObject race = boardRace.entrySet().isEmpty() ? teamRace : boardRace;
        final String rawBaselineWarning = buildMetricBaselineWarning(payload, team, race, chutesLadders);
        final String metricBaselineWarning = isOfflineWomContext(playerRsn) ? loggedOutBaselineWarning(rawBaselineWarning) : rawBaselineWarning;
        final JsonArray pendingProofTaskArray = boardRace.has("pendingProofTasks")
            ? jsonArray(boardRace, "pendingProofTasks")
            : (teamRace.has("pendingProofTasks") ? jsonArray(teamRace, "pendingProofTasks") : jsonArray(race, "pendingProofTasks"));
        final String currentTileId = jsonString(race, "currentTileId");
        final String visitId = jsonString(race, "visitId");
        final String bingoName = jsonString(payload, "bingoName");
        final String teamName = jsonString(payload, "teamName");
        final List<OverlayTask> tasks = parseOverlayTasks(payload, chutesLadders, currentTileId, visitId);
        bingoOverlayState = new BingoOverlayState(true, bingoName, teamName, jsonString(payload, "overlayDateTime"), tasks);
        handleSubmissionNotifications(jsonArray(payload, "submissionNotifications"), playerRsn);
        handleCompletionNotifications(jsonArray(payload, "completionNotifications"), playerRsn);

        final JsonObject cachedPayload = parseResponseJson(payload.toString());
        cachedPayload.remove("overlayDateTime");
        cachedPayload.remove("submissionNotifications");
        cachedPayload.remove("completionNotifications");
        cachedPayload.remove("boardRevision");
        cachedPayload.remove("notificationRevision");
        cachedPayload.remove("unchanged");
        final String payloadSignature = cachedPayload.toString();
        if (payloadSignature.equals(bingoBoardCachedPayload))
        {
            return bingoBoardState;
        }
        bingoBoardCachedPayload = payloadSignature;
        bingoBoardArtworkPayload = cachedPayload;
        composedMetricImages.clear();
        composedItemImages.clear();

        final int rowsCount = Math.max(1, jsonInt(team, "rowsCount"));
        final int colsCount = Math.max(1, jsonInt(team, "colsCount"));
        final List<String> teamMembers = parseBoardTeamMembers(team);
        final JsonArray gridArray = jsonArray(team, "grid");
        final List<List<BingoBoardCell>> grid = new ArrayList<>();
        final Set<String> additionalProofVisits = new HashSet<>();
        for (JsonElement rowElement : gridArray)
        {
            if (!rowElement.isJsonArray())
            {
                continue;
            }

            final List<BingoBoardCell> row = new ArrayList<>();
            for (JsonElement tileElement : rowElement.getAsJsonArray())
            {
                if (!tileElement.isJsonObject())
                {
                    continue;
                }

                final JsonObject originalTile = tileElement.getAsJsonObject();
                final boolean revealed = !chutesLadders || jsonBoolean(originalTile, "isRevealed");
                final JsonObject tile = revealed ? originalTile : new JsonObject();
                final int squareNumber = jsonInt(originalTile, "squareNumber");
                final String tileVisitId = jsonString(tile, "visitId");
                if (chutesLadders && revealed && !tileVisitId.isEmpty()
                    && jsonBoolean(tile, "canSubmitVisitProof") && !jsonBoolean(tile, "isCompleted"))
                {
                    additionalProofVisits.add(jsonString(tile, "id") + "/" + tileVisitId);
                }
                final boolean actionable = !chutesLadders || (revealed
                    && (!tile.has("isActiveVisit") || jsonBoolean(tile, "isActiveVisit"))
                    && "active".equals(jsonString(race, "status"))
                    && !currentTileId.isEmpty() && currentTileId.equals(jsonString(tile, "id"))
                    && !visitId.isEmpty() && visitId.equals(tileVisitId)
                    && squareNumber > 0 && squareNumber == jsonInt(race, "position"));
                final String tileType = normalizeName(jsonString(tile, "tileType"));
                final String label = "multi_metric".equals(tileType)
                    ? firstNonBlank(multiMetricTileLabel(tile), jsonString(tile, "label"), "Multi metric")
                    : firstNonBlank(
                        jsonString(tile, "label"),
                        jsonString(tile, "dropItemName"),
                        multiItemTileLabel(tile),
                        jsonString(tile, "metricLabel"),
                        normalizeTileTypeLabel(jsonString(tile, "tileType"))
                    );
                row.add(new BingoBoardCell(
                    jsonString(tile, "id"),
                    boardWorkerNames(tile),
                    boardWorkerNames(tile).stream().anyMatch(name -> normalizeName(name).equals(normalizeName(playerRsn))),
                    revealed ? label : "",
                    revealed ? buildBoardTooltip(tile) : "",
                    revealed ? buildBoardDetails(tile) : "",
                    buildBoardProgressText(tile),
                    jsonBoolean(tile, "isCompleted"),
                    jsonBoolean(tile, "pendingClaim"),
                    jsonString(tile, "tileType"),
                    jsonString(tile, "metricKey"),
                    jsonString(tile, "metricLabel"),
                    Math.max(0L, jsonLong(tile, "progressValue")),
                    Math.max(0L, jsonLong(tile, "pendingProgressValue")),
                    Math.max(0L, jsonLong(tile, "targetValue")),
                    Math.max(1, jsonInt(tile, "requiredCompletions")),
                    Math.max(0, jsonInt(tile, "approvedCompletions")),
                    Math.max(0, jsonInt(tile, "pendingCompletions")),
                    parseMultiItemTileItems(tile),
                    boardTileImage(endpoint, tile),
                    multiMetricTileAcceptsScreenshotProof(tile),
                    squareNumber, revealed, tileVisitId, actionable, chutesLadders, jsonInt(tile, "dropItemId")
                ));
            }
            if (!row.isEmpty())
            {
                grid.add(row);
            }
        }

        final List<BingoBoardCell> pendingProofTasks = new ArrayList<>();
        for (JsonElement taskElement : pendingProofTaskArray)
        {
            if (!taskElement.isJsonObject())
            {
                continue;
            }
            final JsonObject task = taskElement.getAsJsonObject();
            final BingoBoardCell pending = parseAdditionalProofTask(task);
            if (pending == null)
            {
                continue;
            }
            final String key = pending.getTileId() + "/" + pending.getVisitId();
            additionalProofVisits.add(key);
            if (pendingProofTasks.stream().noneMatch(existing -> key.equals(existing.getTileId() + "/" + existing.getVisitId())))
            {
                pendingProofTasks.add(pending);
            }
        }

        return new BingoBoardState(true, bingoName, teamName, teamMembers, rowsCount, colsCount, grid,
            gameType, chutesLadders ? parseChutesLadders(race) : null, Collections.unmodifiableSet(additionalProofVisits),
            Collections.unmodifiableList(pendingProofTasks), metricBaselineWarning);
    }

    private static String buildMetricBaselineWarning(JsonObject payload, JsonObject team, JsonObject race, boolean chutesLadders)
    {
        if (!chutesLadders)
        {
            return "";
        }
        final String status = jsonString(race, "status");
        if ("finished".equals(status) || "completed".equals(status))
        {
            return "";
        }
        final String tileId = jsonString(race, "currentTileId");
        final String visitId = jsonString(race, "visitId");
        boolean currentMetricVisit = false;
        for (JsonElement rowElement : jsonArray(team, "grid"))
        {
            if (!rowElement.isJsonArray())
            {
                continue;
            }
            for (JsonElement tileElement : rowElement.getAsJsonArray())
            {
                if (!tileElement.isJsonObject())
                {
                    continue;
                }
                final JsonObject tile = tileElement.getAsJsonObject();
                final String tileType = normalizeName(jsonString(tile, "tileType"));
                if (tileId.equals(jsonString(tile, "id")) && !visitId.isEmpty()
                    && visitId.equals(jsonString(tile, "visitId"))
                    && ("metric".equals(tileType) || "multi_metric".equals(tileType))
                    && jsonBoolean(tile, "isRevealed") && !jsonBoolean(tile, "isCompleted"))
                {
                    currentMetricVisit = true;
                    break;
                }
            }
            if (currentMetricVisit)
            {
                break;
            }
        }
        if (!currentMetricVisit)
        {
            return "";
        }
        if (!payload.has("metricBaseline") || !payload.get("metricBaseline").isJsonObject())
        {
            return "preparing".equals(status)
                ? "New visit: new baseline required, even on the same square. Log out, click Update WOM, then log back in."
                : "";
        }
        final JsonObject baseline = payload.getAsJsonObject("metricBaseline");
        if (!baseline.has("ready") || !jsonBoolean(baseline, "ready"))
        {
            return jsonBoolean(baseline, "captured")
                ? "Waiting for teammate baselines."
                : "New visit: new baseline required, even on the same square. Log out, click Update WOM, then log back in.";
        }
        return "";
    }

    static String loggedOutBaselineWarning(String warning)
    {
        return warning.startsWith("New visit:")
            ? "New visit: new baseline required, even on the same square. You are logged out. Click Update WOM, then log back in."
            : warning;
    }

    private static BingoBoardCell parseAdditionalProofTask(JsonObject task)
    {
        final String tileId = firstNonBlank(jsonString(task, "id"), jsonString(task, "tileId"));
        final String visitId = jsonString(task, "visitId");
        final String tileType = normalizeName(jsonString(task, "tileType"));
        final boolean supportedType = supportsAdditionalProofType(tileType, multiMetricTileAcceptsScreenshotProof(task));
        if (tileId.isEmpty() || visitId.isEmpty() || jsonInt(task, "squareNumber") < 1
            || !jsonBoolean(task, "isVisible") || !jsonBoolean(task, "isRevealed")
            || !jsonBoolean(task, "canSubmitVisitProof") || jsonBoolean(task, "isCompleted") || !supportedType)
        {
            return null;
        }

        final String label = "multi_metric".equals(tileType)
            ? firstNonBlank(multiMetricTileLabel(task), jsonString(task, "label"), "Multi metric")
            : firstNonBlank(jsonString(task, "label"), jsonString(task, "dropItemName"),
                multiItemTileLabel(task), jsonString(task, "metricLabel"), normalizeTileTypeLabel(tileType));
        final List<BingoBoardItem> items = parseMultiItemTileItems(task);
        final List<String> workers = boardWorkerNames(task);
        return new BingoBoardCell(tileId, workers, false, label, buildBoardTooltip(task), buildBoardDetails(task),
            buildBoardProgressText(task), false, jsonBoolean(task, "isProvisionallyComplete"), tileType,
            jsonString(task, "metricKey"), jsonString(task, "metricLabel"), Math.max(0L, jsonLong(task, "progressValue")),
            Math.max(0L, jsonLong(task, "pendingProgressValue")), Math.max(0L, jsonLong(task, "targetValue")),
            Math.max(1, jsonInt(task, "requiredCompletions")), Math.max(0, jsonInt(task, "approvedCompletions")),
            Math.max(0, jsonInt(task, "pendingCompletions")), items, null,
            multiMetricTileAcceptsScreenshotProof(task), jsonInt(task, "squareNumber"), true, visitId, false, true,
            jsonInt(task, "dropItemId"));
    }

    private static boolean supportsAdditionalProofType(String tileType, boolean screenshotProofEnabled)
    {
        return "manual".equals(tileType) || "drop".equals(tileType) || "multi_item".equals(tileType)
            || ("multi_metric".equals(tileType) && screenshotProofEnabled);
    }

    private static String gameType(JsonObject payload)
    {
        final String type = firstNonBlank(jsonString(payload, "gameType"), jsonString(jsonObject(payload, "team"), "gameType"));
        return "chutes_ladders".equals(type) ? "chutes_ladders" : "bingo";
    }

    private static List<OverlayTask> parseOverlayTasks(JsonObject payload, boolean race, String tileId, String visitId)
    {
        final List<OverlayTask> tasks = new ArrayList<>();
        for (JsonElement element : jsonArray(payload, "overlayTasks"))
        {
            if (!element.isJsonObject())
            {
                continue;
            }
            final JsonObject task = element.getAsJsonObject();
            if (race && (tileId.isEmpty() || visitId.isEmpty()
                || !tileId.equals(jsonString(task, "tileId")) || !visitId.equals(jsonString(task, "visitId"))))
            {
                continue;
            }
            final String label = firstNonBlank(jsonString(task, "label"), normalizeTileTypeLabel(jsonString(task, "tileType")), "Task");
            final List<String> requirements = new ArrayList<>();
            for (JsonElement entry : jsonArray(task, "requirements"))
            {
                if (!entry.isJsonObject())
                {
                    continue;
                }
                final JsonObject requirement = entry.getAsJsonObject();
                final long pending = jsonLong(requirement, "pendingProgressValue");
                final long target = jsonLong(requirement, "targetValue");
                final String progress = formatMetricValue(jsonLong(requirement, "progressValue"))
                    + (target > 0 ? " / " + formatMetricValue(target) : "")
                    + (pending > 0 ? " (+" + formatMetricValue(pending) + " pending)" : "");
                requirements.add(firstNonBlank(jsonString(requirement, "label"), "Target") + ": " + progress);
            }
            tasks.add(new OverlayTask(label, jsonString(task, "progressText"), jsonString(task, "status"), requirements));
        }
        return tasks;
    }

    private ChutesLaddersState parseChutesLadders(JsonObject race)
    {
        final List<BoardConnection> connections = new ArrayList<>();
        for (JsonElement entry : jsonArray(race, "connections"))
        {
            if (entry.isJsonObject())
            {
                final JsonObject connection = entry.getAsJsonObject();
                connections.add(new BoardConnection(jsonInt(connection, "from"), jsonInt(connection, "to")));
            }
        }
        final List<BoardPiece> pieces = new ArrayList<>();
        final String websiteBase = resolveEndpointBase(config.websiteBaseUrl());
        for (JsonElement entry : jsonArray(race, "pieces"))
        {
            if (entry.isJsonObject())
            {
                final JsonObject piece = entry.getAsJsonObject();
                pieces.add(new BoardPiece(jsonString(piece, "teamId"), jsonString(piece, "teamName"),
                    jsonInt(piece, "position"), jsonInt(piece, "finishPlace"),
                    loadBoardTileImage(configuredPieceUrl(websiteBase, jsonString(piece, "pieceUrl")))));
            }
        }
        final Set<Integer> visited = new HashSet<>();
        for (JsonElement square : jsonArray(race, "visitedSquares"))
        {
            if (square.isJsonPrimitive() && square.getAsJsonPrimitive().isNumber())
            {
                visited.add(square.getAsInt());
            }
        }
        return new ChutesLaddersState(jsonInt(race, "position"), jsonString(race, "status"),
            jsonString(race, "visitId"), jsonString(race, "currentTileId"), jsonInt(race, "finishPlace"), visited, pieces, connections);
    }

    private static String configuredPieceUrl(String websiteBase, String pieceUrl)
    {
        if (websiteBase.isEmpty() || pieceUrl.isEmpty())
        {
            return "";
        }
        try
        {
            final URI base = URI.create(websiteBase + "/");
            final URI url = base.resolve(pieceUrl);
            return base.getScheme().equalsIgnoreCase(url.getScheme())
                && base.getAuthority() != null && base.getAuthority().equalsIgnoreCase(url.getAuthority()) ? url.toString() : "";
        }
        catch (IllegalArgumentException ex)
        {
            return "";
        }
    }

    private static List<String> parseBoardTeamMembers(JsonObject team)
    {
        final List<String> members = new ArrayList<>();
        final Set<String> seenNames = new HashSet<>();
        for (JsonElement participantElement : jsonArray(team, "participants"))
        {
            if (!participantElement.isJsonObject())
            {
                continue;
            }

            final String displayName = firstNonBlank(
                jsonString(participantElement.getAsJsonObject(), "rsnLabel"),
                jsonString(participantElement.getAsJsonObject(), "rsn")
            );
            final String normalized = normalizeName(displayName);
            if (!normalized.isEmpty() && seenNames.add(normalized))
            {
                members.add(displayName);
            }
        }
        return members;
    }

    private Set<Integer> cachedBingoBoardDropTileItemIds()
    {
        if (!bingoBoardState.isVisible() || bingoBoardCachedPayload.isEmpty())
        {
            return null;
        }

        try
        {
            final JsonObject payload = parseResponseJson(bingoBoardCachedPayload);
            if (!jsonBoolean(payload, "active") || !jsonBoolean(payload, "matched"))
            {
                return null;
            }

            final Set<Integer> itemIds = new HashSet<>();
            final JsonObject team = jsonObject(payload, "team");
            for (JsonElement rowElement : jsonArray(team, "grid"))
            {
                if (!rowElement.isJsonArray())
                {
                    continue;
                }

                for (JsonElement tileElement : rowElement.getAsJsonArray())
                {
                    if (!tileElement.isJsonObject())
                    {
                        continue;
                    }

                    final JsonObject tile = tileElement.getAsJsonObject();
                    final String tileType = normalizeName(jsonString(tile, "tileType"));
                    if (!("drop".equals(tileType) || "multi_item".equals(tileType)) || bingoDropTileIsComplete(tile))
                    {
                        continue;
                    }

                    final int dropItemId = jsonInt(tile, "dropItemId");
                    if (dropItemId > 0)
                    {
                        itemIds.add(dropItemId);
                    }
                    if ("multi_item".equals(tileType))
                    {
                        itemIds.addAll(multiItemTileItemIds(tile));
                    }
                }
            }
            return itemIds;
        }
        catch (RuntimeException ex)
        {
            return null;
        }
    }

    private static boolean multiMetricTileAcceptsScreenshotProof(JsonObject tile)
    {
        if (!"multi_metric".equals(normalizeName(jsonString(tile, "tileType"))))
        {
            return false;
        }
        for (JsonElement metricElement : jsonArray(tile, "multiMetrics"))
        {
            if (metricElement.isJsonObject() && jsonBoolean(metricElement.getAsJsonObject(), "screenshotProofEnabled"))
            {
                return true;
            }
        }
        return false;
    }

    private static String multiMetricTileLabel(JsonObject tile)
    {
        if (!"multi_metric".equals(normalizeName(jsonString(tile, "tileType"))))
        {
            return "";
        }

        final List<String> labels = new ArrayList<>();
        for (JsonElement metricElement : jsonArray(tile, "multiMetrics"))
        {
            if (!metricElement.isJsonObject())
            {
                continue;
            }
            final String label = multiMetricEntryLabel(metricElement.getAsJsonObject());
            if (!label.isEmpty())
            {
                labels.add(label);
            }
        }
        if (labels.isEmpty())
        {
            return "";
        }
        if (labels.size() == 1)
        {
            return labels.get(0);
        }
        return labels.get(0) + " / " + labels.get(1) + (labels.size() > 2 ? " +" + (labels.size() - 2) : "");
    }

    private static String multiMetricEntryLabel(JsonObject metric)
    {
        final String configuredLabel = cleanText(jsonString(metric, "label"));
        if (!configuredLabel.isEmpty())
        {
            return configuredLabel;
        }

        String value = cleanText(jsonString(metric, "metricKey"));
        final int separator = value.indexOf(':');
        if (separator >= 0)
        {
            value = value.substring(separator + 1);
        }
        value = value.replace('_', ' ').replace('-', ' ').trim();
        if (value.isEmpty())
        {
            return "Metric";
        }
        final StringBuilder label = new StringBuilder();
        for (String part : value.split("\\s+"))
        {
            if (part.isEmpty())
            {
                continue;
            }
            if (label.length() > 0)
            {
                label.append(' ');
            }
            label.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return label.toString();
    }

    private static String buildBoardTooltip(JsonObject tile)
    {
        final List<String> lines = new ArrayList<>();
        final String description = cleanText(jsonString(tile, "description"));
        if (!description.isEmpty())
        {
            lines.add(escapeTooltipHtml(description));
        }

        final String tileType = normalizeName(jsonString(tile, "tileType"));
        if ("multi_item".equals(tileType))
        {
            final int requiredCount = Math.max(1, jsonInt(tile, "multiItemRequiredCount"));
            if ("all".equals(normalizeName(jsonString(tile, "multiItemRequirement"))))
            {
                lines.add("<b>Rules:</b> All listed items are required.");
            }
            else
            {
                lines.add("<b>Rules:</b> Any " + requiredCount + " listed item" + (requiredCount == 1 ? " is" : "s are") + " required.");
            }
            if ("unique".equals(normalizeName(jsonString(tile, "multiItemCountMode"))))
            {
                lines.add("Each counted submission must be a different item.");
            }
            final String memberRule = normalizeName(jsonString(tile, "multiItemMemberRule"));
            if ("same".equals(memberRule))
            {
                lines.add("Every counted item must come from the same team member.");
            }
            else if ("different".equals(memberRule) || jsonBoolean(tile, "multiItemRequireDifferentMembers"))
            {
                lines.add("Each counted item must come from a different team member.");
            }
        }
        else if (("manual".equals(tileType) || "drop".equals(tileType))
            && "one_per_account".equals(normalizeName(jsonString(tile, "repeatContributionMode"))))
        {
            lines.add("<b>Rules:</b> Each counted claim must be from a different team account.");
        }

        if ("multi_metric".equals(tileType))
        {
            lines.add("<b>Required metrics:</b>");
            for (JsonElement metricElement : jsonArray(tile, "multiMetrics"))
            {
                if (!metricElement.isJsonObject())
                {
                    continue;
                }
                final JsonObject metric = metricElement.getAsJsonObject();
                final long target = Math.max(1L, jsonLong(metric, "targetValue"));
                final long progress = Math.max(0L, jsonLong(metric, "progressValue"));
                lines.add(escapeTooltipHtml(multiMetricEntryLabel(metric)) + ": "
                    + compactMetricValue(Math.min(progress, target)) + "/" + compactMetricValue(target));
            }
        }

        if ("participant".equals(normalizeName(jsonString(tile, "metricScope"))))
        {
            lines.add("<b>Rules:</b> One team account must meet this metric.");
        }
        return lines.isEmpty() ? "" : "<html>" + String.join("<br>", lines) + "</html>";
    }

    private static List<String> boardWorkerNames(JsonObject tile)
    {
        final List<String> names = new ArrayList<>();
        if (!jsonBoolean(tile, "isCompleted"))
        {
            for (JsonElement element : jsonArray(tile, "workers"))
            {
                if (element.isJsonObject())
                {
                    final String name = cleanText(jsonString(element.getAsJsonObject(), "rsn"));
                    if (!name.isEmpty())
                    {
                        names.add(name);
                    }
                }
            }
        }
        return names;
    }

    void loadBingoTileDetails(BingoBoardCell cell, Consumer<String> callback)
    {
        clientThread.invoke(() -> {
            final ClanChannel channel = client.getClanChannel();
            final boolean available = client.getGameState() == GameState.LOGGED_IN && channel != null
                && (clanChatRelayClanName.isEmpty() || normalizeName(channel.getName()).equals(clanChatRelayClanName));
            final Set<String> onlineNames = new HashSet<>();
            if (available)
            {
                channel.getMembers().forEach(member -> onlineNames.add(normalizeName(member.getName())));
            }
            final List<String> workers = new ArrayList<>();
            for (String name : cell.getWorkerNames())
            {
                final boolean online = onlineNames.contains(normalizeName(name));
                final String color = !available ? "999999" : online ? "49e064" : "e05a5a";
                final String status = !available ? "Unknown" : online ? "Online" : "Offline";
                workers.add("<font color='#" + color + "'>&#9679;</font> " + escapeTooltipHtml(name)
                    + " <small>(" + status + ")</small>");
            }
            final String workerSection = workers.isEmpty() ? "" : "<b>Working on this</b><br>"
                + String.join("<br>", workers) + "<br>Everyone on the team can still contribute.<br><br>";
            final String html = "<html>" + workerSection + cell.getDetailsText().replaceFirst("<html>", "");
            SwingUtilities.invokeLater(() -> callback.accept(html));
        });
    }

    private static String buildBoardDetails(JsonObject tile)
    {
        final List<String> sections = new ArrayList<>();
        final String description = cleanText(jsonString(tile, "description"));
        if (!description.isEmpty())
        {
            sections.add("<b>Description</b><br>" + escapeTooltipHtml(description));
        }

        final String tileType = normalizeName(jsonString(tile, "tileType"));
        sections.add("<b>Tracking</b><br>" + escapeTooltipHtml(boardTrackingLabel(tileType)));

        final String target = boardTargetLabel(tile, tileType);
        if (!target.isEmpty())
        {
            sections.add("<b>Target</b><br>" + escapeTooltipHtml(target));
        }

        sections.add("<b>Eligible players</b><br>"
            + ("participant".equals(normalizeName(jsonString(tile, "metricScope")))
                ? "One team account must meet the target."
                : "Any team member may contribute."));
        sections.add("<b>Proof</b><br>" + escapeTooltipHtml(boardProofLabel(tile, tileType)));

        String rules = buildBoardTooltip(tile).replace("<html>", "").replace("</html>", "");
        if (!description.isEmpty())
        {
            final String escapedDescription = escapeTooltipHtml(description);
            if (rules.equals(escapedDescription))
            {
                rules = "";
            }
            else if (rules.startsWith(escapedDescription + "<br>"))
            {
                rules = rules.substring(escapedDescription.length() + "<br>".length());
            }
        }
        if (!rules.isEmpty())
        {
            sections.add("<b>What counts</b><br>" + rules);
        }
        return "<html>" + String.join("<br><br>", sections) + "</html>";
    }

    private static String boardTrackingLabel(String tileType)
    {
        switch (tileType)
        {
            case "metric":
                return "Wise Old Man metric";
            case "multi_metric":
                return "Wise Old Man metrics";
            case "drop":
                return "Automatic loot drop";
            case "multi_item":
                return "Multiple item proofs";
            case "manual":
                return "Manual screenshot proof";
            case "wildcard":
                return "Wildcard proof";
            default:
                return "Manual completion";
        }
    }

    private static String boardTargetLabel(JsonObject tile, String tileType)
    {
        if ("metric".equals(tileType))
        {
            final String label = firstNonBlank(jsonString(tile, "metricLabel"), "Metric");
            return label + ": " + compactMetricValue(Math.max(0L, jsonLong(tile, "targetValue")))
                + metricProgressSuffix(label);
        }
        if ("multi_metric".equals(tileType))
        {
            return "Complete every listed metric.";
        }

        final int required = Math.max(1, jsonInt(tile, "requiredCompletions"));
        if ("multi_item".equals(tileType))
        {
            return "all".equals(normalizeName(jsonString(tile, "multiItemRequirement")))
                ? "All listed items."
                : required + " listed item" + (required == 1 ? "." : "s.");
        }
        return required + " completion" + (required == 1 ? "." : "s.");
    }

    private static String boardProofLabel(JsonObject tile, String tileType)
    {
        if ("metric".equals(tileType) || "multi_metric".equals(tileType))
        {
            return "Wise Old Man confirms progress automatically.";
        }
        if ("drop".equals(tileType))
        {
            return "Loot is detected automatically. Use the yellow camera button only if it is missed.";
        }
        return "Use the yellow camera button to submit screenshot proof.";
    }

    private static String escapeTooltipHtml(String value)
    {
        return value.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\n", "<br>");
    }

    private static String buildBoardProgressText(JsonObject tile)
    {
        final int approvedCompletions = Math.max(0, jsonInt(tile, "approvedCompletions"));
        final int pendingCompletions = Math.max(0, jsonInt(tile, "pendingCompletions"));
        final int requiredCompletions = Math.max(1, jsonInt(tile, "requiredCompletions"));
        final String tileType = normalizeName(jsonString(tile, "tileType"));
        if (("manual".equals(tileType) || "drop".equals(tileType) || "multi_item".equals(tileType))
            && (requiredCompletions > 1 || "drop".equals(tileType) || "multi_item".equals(tileType)))
        {
            if (pendingCompletions <= 0 && requiredCompletions <= 1)
            {
                return Math.min(approvedCompletions, requiredCompletions) + "/" + requiredCompletions;
            }
            return Math.min(approvedCompletions, requiredCompletions) + "(+" + pendingCompletions + ")/" + requiredCompletions;
        }

        final long targetValue = Math.max(0L, jsonLong(tile, "targetValue"));
        if ("metric".equals(tileType) && targetValue > 0L)
        {
            final long progressValue = Math.max(0L, jsonLong(tile, "progressValue"));
            final long pendingProgressValue = Math.min(
                Math.max(0L, jsonLong(tile, "pendingProgressValue")),
                Math.max(0L, targetValue - Math.min(progressValue, targetValue))
            );
            final String suffix = metricProgressSuffix(jsonString(tile, "metricLabel"));
            if (pendingProgressValue > 0L)
            {
                return compactMetricValue(Math.min(progressValue, targetValue)) + "(+" + compactMetricValue(pendingProgressValue) + ")/" + compactMetricValue(targetValue) + suffix;
            }
            return compactMetricValue(Math.min(progressValue, targetValue)) + "/" + compactMetricValue(targetValue) + suffix;
        }

        if ("multi_metric".equals(tileType))
        {
            int total = 0;
            int complete = 0;
            for (JsonElement metricElement : jsonArray(tile, "multiMetrics"))
            {
                if (!metricElement.isJsonObject())
                {
                    continue;
                }
                final JsonObject metric = metricElement.getAsJsonObject();
                final long target = Math.max(1L, jsonLong(metric, "targetValue"));
                final long progress = Math.max(0L, jsonLong(metric, "progressValue"));
                total++;
                if (jsonBoolean(metric, "isMet") || progress >= target)
                {
                    complete++;
                }
            }
            return total > 0 ? complete + "/" + total + " metrics" : "";
        }

        if (approvedCompletions > 0)
        {
            return approvedCompletions + "/" + requiredCompletions;
        }

        return "";
    }

    private String configuredWebsiteApiUrl(String endpoint, String apiPath)
    {
        if (!apiPath.startsWith("/api/"))
        {
            return "";
        }

        try
        {
            return URI.create(endpoint).resolve(apiPath).toString();
        }
        catch (IllegalArgumentException ex)
        {
            return "";
        }
    }

    private BufferedImage boardTileImage(String endpoint, JsonObject tile)
    {
        final String tileId = cleanText(jsonString(tile, "id"));
        if (!tileId.isEmpty() && !cleanText(jsonString(tile, "backgroundImageStorageName")).isEmpty())
        {
            final String imagePath = cleanText(jsonString(tile, "backgroundImageUrl"));
            if (!imagePath.isEmpty())
            {
                return loadBoardTileImage(configuredWebsiteApiUrl(endpoint, imagePath + (imagePath.contains("?") ? "&" : "?") + "format=png"));
            }
            final String updatedAt = cleanText(jsonString(tile, "backgroundImageUpdatedAt"));
            final String version = updatedAt.isEmpty() ? "" : "&v=" + urlEncode(updatedAt);
            return loadBoardTileImage(configuredWebsiteApiUrl(endpoint, "/api/bingo-tile-background.php?id=" + urlEncode(tileId) + "&format=png" + version));
        }

        if ("multi_item".equals(normalizeName(jsonString(tile, "tileType"))))
        {
            return multiItemTileImage(tile);
        }

        if ("multi_metric".equals(normalizeName(jsonString(tile, "tileType"))))
        {
            return multiMetricTileImage(endpoint, tile);
        }

        int itemId = jsonInt(tile, "dropItemId");
        if (itemId > 0)
        {
            try
            {
                final AsyncBufferedImage image = itemManager.getImage(itemId);
                observeBoardItemImage(image);
                return image;
            }
            catch (RuntimeException ex)
            {
                debugLog("RuneLite item image failed for item {}: {}", itemId, ex.getMessage());
            }
            return null;
        }

        final String metricKey = cleanText(jsonString(tile, "metricKey"));
        if ("metric".equals(normalizeName(jsonString(tile, "tileType"))))
        {
            return loadBoardTileImage(boardMetricIconUrl(endpoint, metricKey));
        }
        return null;
    }

    private String boardMetricIconUrl(String endpoint, String metricKey)
    {
        if ("computed:overall_xp".equals(metricKey))
        {
            try { return URI.create(endpoint).resolve("/assets/wom-icon.png").toString(); }
            catch (IllegalArgumentException ex) { return ""; }
        }
        if (metricKey.startsWith("skill:") || metricKey.startsWith("boss:") || metricKey.startsWith("activity:"))
        {
            return configuredWebsiteApiUrl(endpoint, "/api/bingo-icon.php?metricKey=" + urlEncode(metricKey) + "&format=png");
        }
        return "";
    }

    private BufferedImage loadBoardTileImage(String imageUrl)
    {
        if (imageUrl.isEmpty())
        {
            return null;
        }

        final BufferedImage cachedImage = loadBoardTileImageFromCache(imageUrl);
        if (cachedImage != null)
        {
            return cachedImage;
        }

        if (queuedBoardImageUrls.add(imageUrl))
        {
            final Request request = new Request.Builder()
                .url(imageUrl)
                .header("Accept", "image/png,image/jpeg,image/webp,image/*")
                .build();
            okHttpClient.newCall(request).enqueue(new Callback()
            {
                @Override
                public void onFailure(Call call, IOException ex)
                {
                    if (config.debug())
                    {
                        log.debug("Failed to load bingo board image {}", imageUrl, ex);
                    }
                    queuedBoardImageUrls.remove(imageUrl);
                }

                @Override
                public void onResponse(Call call, Response response)
                {
                    try (Response closeableResponse = response)
                    {
                        if (!closeableResponse.isSuccessful() || closeableResponse.body() == null)
                        {
                            return;
                        }
                        final byte[] imageBytes = closeableResponse.body().bytes();
                        final BufferedImage image = ImageIO.read(new ByteArrayInputStream(imageBytes));
                        if (image != null)
                        {
                            bingoBoardImageCache.put(imageUrl, image);
                            storeCachedPluginImage(imageUrl, imageBytes);
                            requestBingoBoardImageRefresh();
                        }
                    }
                    catch (IOException | RuntimeException ex)
                    {
                        if (config.debug())
                        {
                            log.debug("Failed to load bingo board image {}", imageUrl, ex);
                        }
                    }
                    finally
                    {
                        queuedBoardImageUrls.remove(imageUrl);
                    }
                }
            });
        }
        return null;
    }

    private BufferedImage loadBoardTileImageFromCache(String imageUrl)
    {
        final BufferedImage memoryImage = bingoBoardImageCache.get(imageUrl);
        if (memoryImage != null)
        {
            return memoryImage;
        }
        if (!boardImageDiskChecked.add(imageUrl)) return null;
        final BufferedImage diskImage = loadCachedPluginImage(imageUrl);
        if (diskImage != null)
        {
            bingoBoardImageCache.put(imageUrl, diskImage);
        }
        return diskImage;
    }

    private BufferedImage multiItemTileImage(JsonObject tile)
    {
        synchronized (composedItemImages)
        {
            return composeMultiItemTileImage(tile);
        }
    }

    private BufferedImage composeMultiItemTileImage(JsonObject tile)
    {
        final List<BufferedImage> images = new ArrayList<>();
        for (JsonElement itemElement : jsonArray(tile, "multiItems"))
        {
            if (!itemElement.isJsonObject())
            {
                continue;
            }
            final JsonObject item = itemElement.getAsJsonObject();
            if (item.has("displayOnTile") && !jsonBoolean(item, "displayOnTile"))
            {
                continue;
            }
            final int itemId = jsonInt(item, "itemId");
            if (itemId <= 0)
            {
                continue;
            }
            try
            {
                final AsyncBufferedImage image = itemManager.getImage(itemId);
                if (image != null)
                {
                    images.add(image);
                    observeBoardItemImage(image);
                }
            }
            catch (RuntimeException ex)
            {
                debugLog("RuneLite item image failed for multi item {}: {}", itemId, ex.getMessage());
            }
            if (images.size() >= 4)
            {
                break;
            }
        }

        if (images.isEmpty())
        {
            return null;
        }
        if (images.size() == 1)
        {
            return images.get(0);
        }

        final List<BufferedImage> imageKey = new ArrayList<>(images);
        final BufferedImage cached = composedItemImages.get(imageKey);
        if (cached != null) return cached;
        final int canvasSize = 96;
        final int slotSize = images.size() <= 2 ? 58 : 44;
        final BufferedImage combined = new BufferedImage(canvasSize, canvasSize, BufferedImage.TYPE_INT_ARGB);
        final Graphics2D graphics = combined.createGraphics();
        try
        {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_SPEED);
            for (int index = 0; index < images.size(); index++)
            {
                final BufferedImage image = images.get(index);
                final int slotX;
                final int slotY;
                if (images.size() == 2)
                {
                    slotX = index == 0 ? 8 : 40;
                    slotY = index == 0 ? 22 : 34;
                }
                else
                {
                    slotX = 8 + (index % 2) * 40;
                    slotY = 8 + (index / 2) * 40;
                }
                drawScaledImage(graphics, image, slotX, slotY, slotSize, slotSize);
            }
        }
        finally
        {
            graphics.dispose();
        }
        composedItemImages.put(imageKey, combined);
        return combined;
    }

    private BufferedImage multiMetricTileImage(String endpoint, JsonObject tile)
    {
        final List<BufferedImage> images = new ArrayList<>();
        for (JsonElement metricElement : jsonArray(tile, "multiMetrics"))
        {
            if (!metricElement.isJsonObject() || images.size() >= 9)
            {
                continue;
            }
            final String metricKey = cleanText(jsonString(metricElement.getAsJsonObject(), "metricKey"));
            final BufferedImage image = loadBoardTileImage(boardMetricIconUrl(endpoint, metricKey));
            if (image != null)
            {
                images.add(image);
            }
        }
        if (images.size() <= 1) return composeBingoTileImages(images);
        return composedMetricImages.computeIfAbsent(new ArrayList<>(images), ParentsGuildPlugin::composeBingoTileImages);
    }

    private static BufferedImage composeBingoTileImages(List<BufferedImage> images)
    {
        if (images.isEmpty())
        {
            return null;
        }
        if (images.size() == 1)
        {
            return images.get(0);
        }

        final int imageCount = Math.min(9, images.size());
        final int columns = imageCount <= 2 ? 2 : (imageCount <= 4 ? 2 : 3);
        final int rows = (int) Math.ceil(imageCount / (double) columns);
        final int cellSize = 48;
        final int canvasWidth = columns * cellSize;
        final int canvasHeight = rows * cellSize;
        final int cellWidth = canvasWidth / columns;
        final int cellHeight = canvasHeight / rows;
        final BufferedImage combined = new BufferedImage(canvasWidth, canvasHeight, BufferedImage.TYPE_INT_ARGB);
        final Graphics2D graphics = combined.createGraphics();
        try
        {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_SPEED);
            for (int index = 0; index < imageCount; index++)
            {
                final int row = index / columns;
                final int itemsInRow = row == rows - 1 ? imageCount - (row * columns) : columns;
                final int rowOffset = ((columns - itemsInRow) * cellWidth) / 2;
                final int column = index % columns;
                drawScaledImage(graphics, cropTransparentBorder(images.get(index)), rowOffset + (column * cellWidth), row * cellHeight, cellWidth, cellHeight);
            }
        }
        finally
        {
            graphics.dispose();
        }
        return combined;
    }

    static BufferedImage cropTransparentBorder(BufferedImage image)
    {
        if (image == null)
        {
            return null;
        }

        int left = image.getWidth();
        int top = image.getHeight();
        int right = -1;
        int bottom = -1;
        for (int y = 0; y < image.getHeight(); y++)
        {
            for (int x = 0; x < image.getWidth(); x++)
            {
                if (((image.getRGB(x, y) >>> 24) & 0xff) == 0)
                {
                    continue;
                }
                left = Math.min(left, x);
                top = Math.min(top, y);
                right = Math.max(right, x);
                bottom = Math.max(bottom, y);
            }
        }
        if (right < left || bottom < top)
        {
            return image;
        }
        return image.getSubimage(left, top, right - left + 1, bottom - top + 1);
    }

    private void observeBoardItemImage(AsyncBufferedImage image)
    {
        if (image != null && observedItemImages.add(image)) image.onLoaded(() -> {
            synchronized (composedItemImages) { composedItemImages.clear(); }
            nativeBoardArtworkDirty.set(true);
            requestBingoBoardImageRefresh();
        });
    }

    private void requestBingoBoardImageRefresh()
    {
        final ScheduledExecutorService owner = womExecutor;
        if (owner == null || owner.isShutdown() || !bingoBoardImageRefreshQueued.compareAndSet(false, true))
        {
            return;
        }
        try {
            owner.schedule(() -> {
                if (owner != womExecutor || owner.isShutdown()) return;
                bingoBoardImageRefreshQueued.set(false);
                refreshBingoBoardImagesFromCache();
            }, BOARD_IMAGE_REFRESH_DEBOUNCE_MILLIS, TimeUnit.MILLISECONDS);
        } catch (RejectedExecutionException ignored) {
            if (owner == womExecutor) bingoBoardImageRefreshQueued.set(false);
        }
    }

    private synchronized void refreshBingoBoardImagesFromCache()
    {
        if (!bingoBoardState.isVisible() || bingoBoardArtworkPayload == null)
        {
            updateBingoBoardPopup();
            return;
        }

        final String endpoint = resolveBingoBoardEndpoint();
        if ((gameAccount.isEmpty() && offlineWomPlayerRsn.isEmpty()) || endpoint.isEmpty())
        {
            updateBingoBoardPopup();
            return;
        }

        final JsonArray artworkGrid = jsonArray(jsonObject(bingoBoardArtworkPayload, "team"), "grid");
        final List<List<BingoBoardCell>> grid = new ArrayList<>();
        boolean changed = false;
        for (int rowIndex = 0; rowIndex < bingoBoardState.getGrid().size(); rowIndex++)
        {
            final List<BingoBoardCell> row = new ArrayList<>();
            final JsonArray artworkRow = rowIndex < artworkGrid.size() && artworkGrid.get(rowIndex).isJsonArray()
                ? artworkGrid.get(rowIndex).getAsJsonArray() : new JsonArray();
            for (int col = 0; col < bingoBoardState.getGrid().get(rowIndex).size(); col++)
            {
                final BingoBoardCell cell = bingoBoardState.getGrid().get(rowIndex).get(col);
                final JsonObject tile = col < artworkRow.size() && artworkRow.get(col).isJsonObject()
                    ? artworkRow.get(col).getAsJsonObject() : new JsonObject();
                final BufferedImage image = cell.isRevealed() ? boardTileImage(endpoint, tile) : null;
                row.add(image == cell.getBackgroundImage() ? cell : cell.withBackgroundImage(image));
                changed |= image != cell.getBackgroundImage();
            }
            grid.add(row);
        }
        ChutesLaddersState race = bingoBoardState.getRace();
        if (race != null)
        {
            final JsonObject rootRace = jsonObject(bingoBoardArtworkPayload, "chutesLadders");
            final JsonObject raceData = rootRace.entrySet().isEmpty()
                ? jsonObject(jsonObject(bingoBoardArtworkPayload, "team"), "chutesLadders") : rootRace;
            final ChutesLaddersState refreshedRace = parseChutesLadders(raceData);
            changed |= !Objects.equals(race, refreshedRace);
            race = refreshedRace;
        }
        final boolean nativeArtworkChanged = nativeBoardArtworkDirty.getAndSet(false);
        if (changed) applyBingoBoardState(bingoBoardState.withGrid(grid).withRace(race));
        else if (nativeArtworkChanged) updateBingoBoardPopup();
    }

    private static void drawScaledImage(Graphics2D graphics, BufferedImage image, int x, int y, int width, int height)
    {
        final double scale = Math.min(width / (double) image.getWidth(), height / (double) image.getHeight());
        final int drawWidth = Math.max(1, (int) Math.ceil(image.getWidth() * scale));
        final int drawHeight = Math.max(1, (int) Math.ceil(image.getHeight() * scale));
        final int drawX = x + ((width - drawWidth) / 2);
        final int drawY = y + ((height - drawHeight) / 2);
        graphics.drawImage(image, drawX, drawY, drawWidth, drawHeight, null);
    }

    // Image loading

    private BufferedImage loadRemoteImage(String imageUrl)
    {
        if (imageUrl.isEmpty())
        {
            return null;
        }

        final BufferedImage cachedImage = bingoBoardImageCache.get(imageUrl);
        if (cachedImage != null)
        {
            return cachedImage;
        }

        final BufferedImage diskCachedImage = loadCachedPluginImage(imageUrl);
        if (diskCachedImage != null)
        {
            bingoBoardImageCache.put(imageUrl, diskCachedImage);
            return diskCachedImage;
        }

        final Request request = new Request.Builder()
            .url(imageUrl)
            .header("Accept", "image/png,image/jpeg,image/webp,image/*")
            .build();
        try (Response response = okHttpClient.newCall(request).execute())
        {
            if (!response.isSuccessful() || response.body() == null)
            {
                return null;
            }

            final byte[] imageBytes = response.body().bytes();
            final BufferedImage image = ImageIO.read(new ByteArrayInputStream(imageBytes));
            if (image != null)
            {
                bingoBoardImageCache.put(imageUrl, image);
                storeCachedPluginImage(imageUrl, imageBytes);
            }
            return image;
        }
        catch (IOException | RuntimeException ex)
        {
            if (config.debug())
            {
                log.debug("Failed to load bingo board image {}", imageUrl, ex);
            }
            return null;
        }
    }

    private BufferedImage loadCachedPluginImage(String imageUrl)
    {
        try
        {
            final Filepath file = pluginImageCacheFile(imageUrl);
            if (!file.isFile() || file.size() <= 0L)
            {
                return null;
            }

            final BufferedImage image;
            try (InputStream input = file.openInputStream())
            {
                image = ImageIO.read(input);
            }
            if (image != null)
            {
                return image;
            }
            file.deleteIfExists();
        }
        catch (IOException | RuntimeException ex)
        {
            if (config.debug())
            {
                log.debug("Failed to read cached ParentsGuild image", ex);
            }
        }
        return null;
    }

    private void storeCachedPluginImage(String imageUrl, byte[] imageBytes)
    {
        if (imageBytes == null || imageBytes.length == 0 || imageBytes.length > 5 * 1024 * 1024)
        {
            return;
        }

        Filepath temporary = null;
        try
        {
            final Filepath target = pluginImageCacheFile(imageUrl);
            final Filepath directory = target.getParent();
            directory.createDirectories();
            temporary = directory.createTempFile("parentsguild-image-", ".tmp");
            try (OutputStream output = temporary.openOutputStream())
            {
                output.write(imageBytes);
                output.flush();
            }
            try
            {
                temporary.moveTo(target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            }
            catch (AtomicMoveNotSupportedException ignored)
            {
                temporary.moveTo(target, StandardCopyOption.REPLACE_EXISTING);
            }
            prunePluginImageCache(directory);
        }
        catch (IOException | RuntimeException ex)
        {
            if (config.debug())
            {
                log.debug("Failed to cache ParentsGuild image {}", imageUrl, ex);
            }
            if (temporary != null)
            {
                try
                {
                    temporary.deleteIfExists();
                }
                catch (IOException | RuntimeException ignored)
                {
                    // The failed cache write is non-critical.
                }
            }
        }
    }

    private Filepath pluginImageCacheFile(String imageUrl) throws IOException
    {
        return getPluginDirectory().join("image-cache", sha1(imageUrl) + ".img");
    }

    private static void prunePluginImageCache(Filepath directory) throws IOException
    {
        final List<Filepath> entries = new ArrayList<>();
        try (Stream<Filepath> files = directory.walk(1))
        {
            files.filter(file -> file.isFile() && file.getFileName().endsWith(".img")).forEach(entries::add);
        }
        long totalBytes = 0L;
        for (Filepath file : entries)
        {
            totalBytes += Math.max(0L, file.size());
        }
        if (totalBytes <= PLUGIN_IMAGE_CACHE_MAX_BYTES)
        {
            return;
        }

        entries.sort((left, right) -> {
            try
            {
                return left.getLastModifiedTime().compareTo(right.getLastModifiedTime());
            }
            catch (IOException ex)
            {
                return 0;
            }
        });
        for (Filepath file : entries)
        {
            if (totalBytes <= PLUGIN_IMAGE_CACHE_MAX_BYTES)
            {
                break;
            }
            final long size = Math.max(0L, file.size());
            file.deleteIfExists();
            totalBytes -= size;
        }
    }

    private static String metricProgressSuffix(String metricLabel)
    {
        final String normalized = normalizeName(metricLabel);
        return normalized.contains("xp") || normalized.contains("experience") ? " xp" : "";
    }

    private static String compactMetricValue(long value)
    {
        final long absolute = Math.abs(value);
        if (absolute >= 1_000_000_000L)
        {
            return compactMetricDecimal(value / 1_000_000_000D) + "b";
        }
        if (absolute >= 1_000_000L)
        {
            return compactMetricDecimal(value / 1_000_000D) + "m";
        }
        if (absolute >= 10_000L)
        {
            return compactMetricDecimal(value / 1_000D) + "k";
        }
        return Long.toString(value);
    }

    // General utilities

    private static String compactMetricDecimal(double value)
    {
        if (Math.abs(value - Math.rint(value)) < 0.000001D)
        {
            return DECIMAL_FORMATS.INTEGER.format(value);
        }
        return DECIMAL_FORMATS.ONE_DECIMAL.format(value);
    }

    private void debugLog(String message, Object... args)
    {
        if (config.debug())
        {
            log.debug(message, args);
        }
    }

    BingoOverlayState getBingoOverlayState()
    {
        return bingoOverlayState;
    }

    boolean showGameOverlay()
    {
        return config.showBingoOverlay();
    }

    boolean gameOverlayBackground()
    {
        return config.gameOverlayBackground();
    }

    boolean useDayFirstDates()
    {
        return config.dayFirstDates();
    }

    boolean useTwentyFourHourTime()
    {
        return config.twentyFourHourTime();
    }

    int bingoOverlayFontSize()
    {
        return config.bingoOverlayFontSize();
    }

    private String formatDisplayDateTime(Instant instant)
    {
        return ParentsGuildDateTimeFormatter.formatDateTime(instant, useDayFirstDates(), useTwentyFourHourTime());
    }

    BingoBoardState getBingoBoardState()
    {
        return bingoBoardState;
    }

    private String currentLocalPlayerName()
    {
        final Player localPlayer = client.getLocalPlayer();
        return localPlayer == null ? "" : cleanText(localPlayer.getName());
    }

    private void sendGameMessage(String message)
    {
        final String cleaned = cleanText(message);
        if (cleaned.isEmpty())
        {
            return;
        }

        clientThread.invoke(() -> client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", cleaned, null));
    }

    private static String firstNonBlank(String... values)
    {
        for (String value : values)
        {
            if (value != null && !value.trim().isEmpty())
            {
                return value.trim();
            }
        }
        return "";
    }

    private static String normalizeSourceName(String value)
    {
        final String cleaned = cleanText(value);
        return cleaned.isEmpty() ? "Unknown source" : cleaned;
    }

    private static String cleanText(String value)
    {
        return Text.removeTags(value == null ? "" : value).trim();
    }

    private static String normalizeName(String value)
    {
        return cleanText(value).replace('\u00A0', ' ').toLowerCase(Locale.US);
    }

    private static boolean sameNormalizedName(String left, String right)
    {
        final String normalizedLeft = normalizeName(left);
        return !normalizedLeft.isEmpty() && normalizedLeft.equals(normalizeName(right));
    }

    private static String normalizeTileTypeLabel(String tileType)
    {
        final String normalized = cleanText(tileType).toLowerCase(Locale.US);
        switch (normalized)
        {
            case "wildcard":
                return "Wild card";
            case "manual":
                return "Manual";
            case "metric":
                return "Metric";
            case "drop":
                return "Drop";
            case "multi_item":
                return "Multi item";
            default:
                return normalized.isEmpty() ? "" : Character.toUpperCase(normalized.charAt(0)) + normalized.substring(1);
        }
    }

    private static String buildEventId(String sourceName, String playerRsn, int itemId, int quantity, String capturedAtUtc)
    {
        final String eventKey = String.join("|",
            sourceName.toLowerCase(Locale.US),
            playerRsn.toLowerCase(Locale.US),
            Integer.toString(itemId),
            Integer.toString(quantity),
            capturedAtUtc
        );
        return sha1(eventKey);
    }

    private static String buildProofEventId(String playerRsn, String tileId, String capturedAtUtc)
    {
        return sha1(String.join("|",
            "proof",
            playerRsn.toLowerCase(Locale.US),
            cleanText(tileId).toLowerCase(Locale.US),
            capturedAtUtc,
            UUID.randomUUID().toString()
        ));
    }

    private static String buildMetricEventId(String playerRsn, String tileId, String metricKey, long targetValue, String achievedAtUtc)
    {
        return sha1(String.join("|",
            "metric",
            playerRsn.toLowerCase(Locale.US),
            cleanText(tileId).toLowerCase(Locale.US),
            cleanText(metricKey).toLowerCase(Locale.US),
            Long.toString(Math.max(0L, targetValue)),
            achievedAtUtc,
            UUID.randomUUID().toString()
        ));
    }

    private static String metricKeyForSkill(Skill skill)
    {
        if (skill == null)
        {
            return "";
        }

        final String name = normalizeName(skill.getName()).replace(' ', '_');
        if (name.isEmpty())
        {
            return "";
        }
        return "skill:" + ("runecraft".equals(name) ? "runecrafting" : name);
    }

    private static String metricKeySlug(String value)
    {
        final StringBuilder builder = new StringBuilder();
        boolean previousUnderscore = false;
        for (char character : normalizeName(value).toCharArray())
        {
            if (Character.isLetterOrDigit(character))
            {
                builder.append(character);
                previousUnderscore = false;
            }
            else if (!previousUnderscore)
            {
                builder.append('_');
                previousUnderscore = true;
            }
        }
        int length = builder.length();
        while (length > 0 && builder.charAt(length - 1) == '_')
        {
            builder.deleteCharAt(length - 1);
            length--;
        }
        return builder.toString();
    }

    private static int parseFirstCount(String value)
    {
        final String cleaned = cleanText(value);
        final StringBuilder digits = new StringBuilder();
        for (int index = 0; index < cleaned.length(); index++)
        {
            final char character = cleaned.charAt(index);
            if (Character.isDigit(character))
            {
                digits.append(character);
            }
            else if (character == ',')
            {
                continue;
            }
            else if (digits.length() > 0)
            {
                break;
            }
        }
        return parsePositiveInt(digits.toString());
    }

    private static int parseTrailingCount(String value)
    {
        return parseFirstCount(value);
    }

    private static int parsePositiveInt(String value)
    {
        try
        {
            return Math.max(0, Integer.parseInt(cleanText(value)));
        }
        catch (RuntimeException ex)
        {
            return 0;
        }
    }

    private static String clueTierFromMessage(String normalizedMessage)
    {
        for (String tier : List.of("beginner", "easy", "medium", "hard", "elite", "master"))
        {
            if (normalizedMessage.contains(" " + tier + " treasure trail"))
            {
                return tier;
            }
        }
        return "";
    }

    private static Instant parseServerUtcInstant(String value)
    {
        final String cleaned = cleanText(value);
        if (cleaned.isEmpty())
        {
            return null;
        }

        try
        {
            return Instant.parse(cleaned.endsWith("Z") ? cleaned : cleaned.replace(' ', 'T') + "Z");
        }
        catch (RuntimeException ignored)
        {
            try
            {
                return LocalDateTime.parse(cleaned, SERVER_UTC_FORMAT).toInstant(ZoneOffset.UTC);
            }
            catch (RuntimeException ex)
            {
                return null;
            }
        }
    }

    private static byte[] toPngBytes(Image image) throws IOException
    {
        final BufferedImage bufferedImage = ImageUtil.bufferedImageFromImage(image);
        final ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        if (!ImageIO.write(bufferedImage, "png", outputStream))
        {
            throw new IOException("PNG encoding was not available");
        }
        return outputStream.toByteArray();
    }

    private NavigationButton buildNavigationButton()
    {
        return NavigationButton.builder()
            .tooltip("ParentsGuild")
            .icon(createToolbarIcon())
            .priority(6)
            .panel(womPanel)
            .build();
    }

    private static BufferedImage createToolbarIcon()
    {
        final BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        final Graphics2D graphics = image.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setColor(new Color(36, 28, 18));
        graphics.fillRoundRect(0, 0, 16, 16, 4, 4);
        graphics.setColor(new Color(204, 170, 74));
        graphics.drawRoundRect(0, 0, 15, 15, 4, 4);
        graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 9));
        graphics.drawString("PG", 2, 11);
        graphics.dispose();
        return image;
    }

    static String formatMetricValue(double value)
    {
        if (Math.abs(value - Math.rint(value)) < 0.000001D)
        {
            return DECIMAL_FORMATS.INTEGER.format(value);
        }
        return DECIMAL_FORMATS.DECIMAL.format(value);
    }

    static String formatWomLeaderboardValue(String metric, double value)
    {
        final double absoluteValue = Math.abs(value);
        if (absoluteValue >= 1_000_000D)
        {
            return DECIMAL_FORMATS.TWO_DECIMAL.format(value / 1_000_000D) + "m";
        }
        if (absoluteValue >= 1_000D)
        {
            return DECIMAL_FORMATS.TWO_DECIMAL.format(value / 1_000D) + "k";
        }
        return DECIMAL_FORMATS.INTEGER.format(value);
    }

    static String describeTimeRemaining(Instant now, Instant endsAt)
    {
        final Duration duration = Duration.between(now, endsAt);
        if (duration.isNegative() || duration.isZero())
        {
            return "ended";
        }

        final long days = duration.toDays();
        final long hours = duration.minusDays(days).toHours();
        final long minutes = duration.minusDays(days).minusHours(hours).toMinutes();
        if (days > 0)
        {
            return days + "d " + hours + "h remaining";
        }
        if (hours > 0)
        {
            return hours + "h " + minutes + "m remaining";
        }
        return Math.max(1, minutes) + "m remaining";
    }

    // JSON helpers

    private JsonObject parseResponseJson(String json)
    {
        try
        {
            final JsonElement element = gson.fromJson(json, JsonElement.class);
            return element != null && element.isJsonObject() ? element.getAsJsonObject() : new JsonObject();
        }
        catch (RuntimeException ex)
        {
            return new JsonObject();
        }
    }

    private static JsonArray jsonArray(JsonObject object, String key)
    {
        if (object == null || !object.has(key) || !object.get(key).isJsonArray())
        {
            return new JsonArray();
        }
        return object.getAsJsonArray(key);
    }

    private static JsonObject jsonObject(JsonObject object, String key)
    {
        if (object == null || !object.has(key) || !object.get(key).isJsonObject())
        {
            return new JsonObject();
        }
        return object.getAsJsonObject(key);
    }

    private static String jsonString(JsonObject object, String key)
    {
        if (object == null || !object.has(key) || object.get(key).isJsonNull())
        {
            return "";
        }
        try
        {
            return object.get(key).getAsString();
        }
        catch (RuntimeException ex)
        {
            return "";
        }
    }

    private static int jsonInt(JsonObject object, String key)
    {
        if (object == null || !object.has(key) || object.get(key).isJsonNull())
        {
            return 0;
        }
        try
        {
            return object.get(key).getAsInt();
        }
        catch (RuntimeException ex)
        {
            return 0;
        }
    }

    private static long jsonLong(JsonObject object, String key)
    {
        if (object == null || !object.has(key) || object.get(key).isJsonNull())
        {
            return 0L;
        }
        try
        {
            return object.get(key).getAsLong();
        }
        catch (RuntimeException ex)
        {
            return 0L;
        }
    }

    private static double jsonDouble(JsonObject object, String key)
    {
        if (object == null || !object.has(key) || object.get(key).isJsonNull())
        {
            return 0D;
        }
        try
        {
            return object.get(key).getAsDouble();
        }
        catch (RuntimeException ex)
        {
            return 0D;
        }
    }

    private static Instant jsonInstant(JsonObject object, String key)
    {
        final String value = jsonString(object, key);
        if (value.isEmpty())
        {
            return null;
        }
        try
        {
            return Instant.parse(value);
        }
        catch (RuntimeException ex)
        {
            try
            {
                return OffsetDateTime.parse(value).toInstant();
            }
            catch (RuntimeException ignored)
            {
                return null;
            }
        }
    }

    private static boolean jsonBoolean(JsonObject object, String key)
    {
        if (object == null || !object.has(key) || object.get(key).isJsonNull())
        {
            return false;
        }
        try
        {
            return object.get(key).getAsBoolean();
        }
        catch (RuntimeException ex)
        {
            final String value = jsonString(object, key).trim().toLowerCase(Locale.US);
            return "1".equals(value) || "true".equals(value) || "yes".equals(value);
        }
    }

    private static String sha1(String input)
    {
        try
        {
            final java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-1");
            final byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            final StringBuilder builder = new StringBuilder(hash.length * 2);
            for (byte value : hash)
            {
                builder.append(String.format("%02x", value));
            }
            return builder.toString();
        }
        catch (java.security.NoSuchAlgorithmException ex)
        {
            throw new IllegalStateException("SHA-1 not available", ex);
        }
    }

    private static final class DECIMAL_FORMATS
    {
        private static final DecimalFormat INTEGER = new DecimalFormat("#,##0");
        private static final DecimalFormat ONE_DECIMAL = new DecimalFormat("#,##0.#");
        private static final DecimalFormat DECIMAL = new DecimalFormat("#,##0.##");
        private static final DecimalFormat TWO_DECIMAL = new DecimalFormat("0.00");
    }

    private enum PluginSyncMode
    {
        UNKNOWN,
        UNIFIED,
        LEGACY
    }

    private static final class PendingXpMetricBatch
    {
        private String eventId;
        private String metricBatchKey;
        private String playerRsn;
        private String tileId;
        private String visitId;
        private String metricKey;
        private String metricLabel;
        private String metricSessionId;
        private long gainedValue;
        private long pluginProgressValue;
        private long targetValue;
        private String capturedAtUtc;
        private long createdAtMillis;
        private long dueAtMillis;
        private boolean inFlight;
        private boolean attempted;

        PendingXpMetricBatch copy()
        {
            final PendingXpMetricBatch copy = new PendingXpMetricBatch();
            copy.eventId = eventId;
            copy.metricBatchKey = metricBatchKey;
            copy.playerRsn = playerRsn;
            copy.tileId = tileId;
            copy.visitId = visitId;
            copy.metricKey = metricKey;
            copy.metricLabel = metricLabel;
            copy.metricSessionId = metricSessionId;
            copy.gainedValue = gainedValue;
            copy.pluginProgressValue = pluginProgressValue;
            copy.targetValue = targetValue;
            copy.capturedAtUtc = capturedAtUtc;
            copy.createdAtMillis = createdAtMillis;
            copy.dueAtMillis = dueAtMillis;
            copy.inFlight = inFlight;
            copy.attempted = attempted;
            return copy;
        }
    }

    // State models

    @Value
    private static class PendingDrop
    {
        String eventId;
        int itemId;
        int quantity;
        String itemName;
        long unitValue;
        String capturedAtUtc;
        DropLocation location;
    }

    @Value
    private static class QueuedLifetimeLoot
    {
        String endpoint;
        String playerRsn;
        String sourceName;
        PendingDrop drop;
        boolean seasonalWorld;
    }

    @Value
    private static class DropLocation
    {
        int worldId;
        int x;
        int y;
        int plane;
    }

    @Value
    static class LeaderboardEntry
    {
        int rank;
        String displayName;
        double gained;
        double start;
        double end;
        boolean localPlayer;
    }

    @Value
    static class CompetitionView
    {
        int id;
        String title;
        String metric;
        Instant startsAt;
        Instant endsAt;
        String timeRemainingText;
        List<LeaderboardEntry> leaderboardEntries;
        LeaderboardEntry localPlayerEntry;
        double gapToNext;
    }

    @Value
    static class ClanProfileState
    {
        boolean available;
        String message;
        String memberId;
        String rsn;
        String displayRank;
        String computedRank;
        String selectedRank;
        int combinedPoints;
        int participationPoints;
        String nextRank;
        int pointsUntilNextRank;
        int totalLevel;
        double overallXp;
        String joinDate;
        int seniorityPoints;
        int botwWins;
        int sotwWins;

        static ClanProfileState unavailable(String message)
        {
            return new ClanProfileState(false, message, "", "", "", "", "", 0, 0, "", 0, 0, 0D, "", 0, 0, 0);
        }
    }

    @Value
    static class BingoActivityState
    {
        String type;
        String label;
        String createdAtUtc;
    }

    @Value
    static class BingoPanelState
    {
        boolean active;
        boolean matched;
        String bingoName;
        String teamName;
        List<String> teamMembers;
        int completedTiles;
        int pendingTiles;
        int remainingTiles;
        List<BingoActivityState> recentActivity;

        static BingoPanelState empty()
        {
            return new BingoPanelState(false, false, "", "", new ArrayList<>(), 0, 0, 0, new ArrayList<>());
        }
    }

    @Value
    static class AnnouncementState
    {
        String message;
        String updatedAtUtc;

        static AnnouncementState empty()
        {
            return new AnnouncementState("", "");
        }
    }

    @Value
    static class QuickLinksState
    {
        String discordInviteCode;
        int womGroupId;

        static QuickLinksState empty()
        {
            return new QuickLinksState("", 0);
        }
    }

    @Value
    static class UpcomingEventState
    {
        String title;
        String type;
        String startsAtUtc;
        String endsAtUtc;
        String eventDate;
        String source;
        int womCompetitionId;
        String description;
        String location;
        String status;
        int interestedCount;
        boolean recurring;
        int recurrenceFrequency;
    }

    @Value
    static class AttendanceMemberState
    {
        String rsn;
        Instant firstSeenAt;
        Instant lastSeenAt;
    }

    @Value
    static class AttendanceSessionState
    {
        boolean active;
        Instant startedAt;
        Map<String, AttendanceMemberState> membersByRsn;

        static AttendanceSessionState inactive()
        {
            return new AttendanceSessionState(false, Instant.EPOCH, Collections.emptyMap());
        }
    }

    @Value
    static class AttendanceSubmission
    {
        String eventName;
        String eventType;
        String hostedBy;
        String attendancePaste;
    }

    @Value
    private static class WomEventsPayload
    {
        String status;
        String lastRefreshedAtUtc;
        boolean stale;
        String detailMessage;
        List<CompetitionView> competitions;
    }

    @Value
    static class WomPanelState
    {
        boolean loading;
        String statusMessage;
        String detailMessage;
        ClanProfileState clanProfile;
        BingoPanelState bingo;
        AnnouncementState announcement;
        QuickLinksState quickLinks;
        List<UpcomingEventState> upcomingEvents;
        List<CompetitionView> competitions;

        static WomPanelState message(String status, String detail)
        {
            return new WomPanelState(false, status, detail, ClanProfileState.unavailable("Clan profile unavailable."), BingoPanelState.empty(), AnnouncementState.empty(), QuickLinksState.empty(), new ArrayList<>(), new ArrayList<>());
        }

        WomPanelState withLoading(boolean nextLoading, String nextStatus)
        {
            return new WomPanelState(nextLoading, nextStatus, detailMessage, clanProfile, bingo, announcement, quickLinks, upcomingEvents, competitions);
        }

        WomPanelState withFailure(String nextStatus, String nextDetail)
        {
            return new WomPanelState(false, nextStatus, nextDetail, clanProfile, bingo, announcement, quickLinks, upcomingEvents, competitions);
        }
    }

    @Value
    static class BingoOverlayState
    {
        boolean visible;
        String bingoName;
        String teamName;
        String timeText;
        List<OverlayTask> tasks;

        static BingoOverlayState hidden()
        {
            return new BingoOverlayState(false, "", "", "", Collections.emptyList());
        }
    }

    @Value
    static class OverlayTask
    {
        String label;
        String progressText;
        String status;
        List<String> requirements;
    }

    @Value
    static class BingoBoardItem
    {
        int itemId;
        String itemName;

        @Override
        public String toString()
        {
            return itemName;
        }
    }

    @Value
    static class BingoBoardCell
    {
        String tileId;
        List<String> workerNames;
        boolean workingByMe;
        String label;
        String tooltipText;
        String detailsText;
        String progressText;
        boolean completed;
        boolean pending;
        String tileType;
        String metricKey;
        String metricLabel;
        long progressValue;
        long pendingProgressValue;
        long targetValue;
        int requiredCompletions;
        int approvedCompletions;
        int pendingCompletions;
        List<BingoBoardItem> multiItems;
        @With BufferedImage backgroundImage;
        boolean screenshotProofEnabled;
        int squareNumber;
        boolean revealed;
        String visitId;
        boolean actionable;
        boolean chutesLadders;
        int dropItemId;

        boolean acceptsDrop(int itemId)
        {
            return ("drop".equals(tileType) && itemId == dropItemId)
                || ("multi_item".equals(tileType)
                    && multiItems.stream().anyMatch(item -> item.getItemId() == itemId));
        }
    }

    @Value
    static class NpcInventoryRewardInteraction
    {
        String npcName;
        long expiresAtMillis;
    }

    @Value
    static class StorageWithdrawalInteraction
    {
        String itemName;
        long expiresAtMillis;
    }

    @Value
    static class RecoveryInteraction
    {
        String sourceName;
        long expiresAtMillis;
    }

    @Value
    @lombok.AllArgsConstructor
    static class BingoBoardState
    {
        boolean visible;
        String bingoName;
        String teamName;
        List<String> teamMembers;
        int rowsCount;
        int colsCount;
        @With List<List<BingoBoardCell>> grid;
        String gameType;
        @With ChutesLaddersState race;
        Set<String> additionalProofVisits;
        List<BingoBoardCell> pendingProofTasks;
        @With String metricBaselineWarning;

        BingoBoardState(boolean visible, String bingoName, String teamName, List<String> teamMembers,
            int rowsCount, int colsCount, List<List<BingoBoardCell>> grid, String gameType, ChutesLaddersState race,
            Set<String> additionalProofVisits, List<BingoBoardCell> pendingProofTasks)
        {
            this(visible, bingoName, teamName, teamMembers, rowsCount, colsCount, grid, gameType, race,
                additionalProofVisits, pendingProofTasks, "");
        }

        BingoBoardState(boolean visible, String bingoName, String teamName, List<String> teamMembers,
            int rowsCount, int colsCount, List<List<BingoBoardCell>> grid, String gameType, ChutesLaddersState race)
        {
            this(visible, bingoName, teamName, teamMembers, rowsCount, colsCount, grid, gameType, race,
                Collections.emptySet(), Collections.emptyList());
        }

        BingoBoardState(boolean visible, String bingoName, String teamName, List<String> teamMembers,
            int rowsCount, int colsCount, List<List<BingoBoardCell>> grid, String gameType, ChutesLaddersState race,
            Set<String> additionalProofVisits)
        {
            this(visible, bingoName, teamName, teamMembers, rowsCount, colsCount, grid, gameType, race,
                additionalProofVisits, Collections.emptyList());
        }

        boolean allowsAdditionalProof(BingoBoardCell cell)
        {
            return visible && isChutesLadders() && cell != null && cell.isChutesLadders()
                && cell.isRevealed() && !cell.isCompleted()
                && supportsAdditionalProofType(normalizeName(cell.getTileType()), cell.isScreenshotProofEnabled())
                && additionalProofVisits.contains(cell.getTileId() + "/" + cell.getVisitId());
        }

        boolean isChutesLadders()
        {
            return race != null;
        }

        String gameLabel()
        {
            return isChutesLadders() ? "Snakes & Ladders" : "Bingo";
        }

        BingoBoardCell currentLanding()
        {
            if (race != null)
            {
                for (List<BingoBoardCell> row : grid)
                {
                    for (BingoBoardCell cell : row)
                    {
                        if (cell.isActionable())
                        {
                            return cell;
                        }
                    }
                }
            }
            return null;
        }

        static BingoBoardState hidden()
        {
            return new BingoBoardState(false, "", "", Collections.emptyList(), 0, 0, Collections.emptyList(),
                "bingo", null, Collections.emptySet(), Collections.emptyList());
        }
    }

    @Value
    static class ChutesLaddersState
    {
        int position;
        String status;
        String visitId;
        String currentTileId;
        int finishPlace;
        Set<Integer> visitedSquares;
        List<BoardPiece> pieces;
        List<BoardConnection> connections;

        String displayStatus()
        {
            switch (status)
            {
                case "active": return "Active";
                case "preparing": return "Preparing";
                case "finished": return finishPlace > 0 ? "Finished #" + finishPlace : "Finished";
                default: return "Waiting for board";
            }
        }
    }

    @Value
    static class BoardPiece
    {
        String teamId;
        String teamName;
        int position;
        int finishPlace;
        BufferedImage image;
    }

    @Value
    static class BoardConnection
    {
        int from;
        int to;
    }
}
