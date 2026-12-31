package com.akf.sparearth.world;

import com.akf.sparearth.AKSpareEarth;
import com.akf.sparearth.api.ResourceWorldInfo;
import com.akf.sparearth.compat.JourneyMapCompat;
import com.akf.sparearth.config.ConfigManager;
import com.akf.sparearth.config.DeletionTiming;
import com.akf.sparearth.config.DimensionSettings;
import com.akf.sparearth.config.SpareEarthConfig;
import com.akf.sparearth.data.ResourceWorldState;
import com.akf.sparearth.data.WorldStatus;
import com.akf.sparearth.player.EntryService;
import com.akf.sparearth.player.LeaveReason;
import com.akf.sparearth.player.PlayerGuard;
import com.akf.sparearth.player.StayTimer;
import com.akf.sparearth.schedule.DeletionScheduler;
import com.akf.sparearth.text.Messages;
import com.akf.sparearth.mixin.MinecraftServerAccessor;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import org.jspecify.annotations.Nullable;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 資源ワールド・資源ネザー・資源エンドのライフサイクル（基本設計 5章、詳細設計 8章）。
 * サーバーごとに、次元の種類（ResourceDimension）ごとに 1 つずつ作る。世代・シード値・削除はそれぞれ別に管理する。
 * サーバースレッドからだけ使う。
 */
public final class ResourceWorldManager {
	private static final Map<ResourceDimension, ResourceWorldManager> INSTANCES = new EnumMap<>(ResourceDimension.class);
	private static MinecraftServer currentServer;
	/** levels マップを変える処理の待ち行列。次元に関係なく 1 つ（詳細設計 4.6）。 */
	private static LevelTaskQueue sharedQueue = new LevelTaskQueue();

	private final MinecraftServer server;
	private final ResourceDimension dimension;
	private final ResourceWorldState state;
	private final WorldFactory factory = new VanillaWorldFactory();
	private final EntryService entryService;
	private final StayTimer stayTimer;
	private final DeletionScheduler scheduler;

	private ServerLevel level;
	private CompletableFuture<ServerLevel> creating;
	private int tickCounter;

	private ResourceWorldManager(MinecraftServer server, ResourceDimension dimension) {
		this.server = server;
		this.dimension = dimension;
		this.state = ResourceWorldState.get(server, dimension);
		this.entryService = new EntryService(this);
		this.stayTimer = new StayTimer(this);
		this.scheduler = new DeletionScheduler(this);
	}

	// ---- インスタンスの管理 ----

	/** SERVER_STARTED から呼ぶ。次元ごとに作り、前回の状態を復元する。 */
	public static void start(MinecraftServer server) {
		PlayerGuard.reset();
		INSTANCES.clear();
		currentServer = server;
		sharedQueue = new LevelTaskQueue();
		for (ResourceDimension d : ResourceDimension.values()) {
			INSTANCES.put(d, new ResourceWorldManager(server, d));
		}
		for (ResourceWorldManager m : INSTANCES.values()) {
			m.restore();
		}
	}

	/** 今のサーバーの、その次元のもの。サーバーが動いていなければ null。 */
	public static @Nullable ResourceWorldManager get(ResourceDimension dimension) {
		return currentServer != null ? INSTANCES.get(dimension) : null;
	}

	public static @Nullable ResourceWorldManager get(MinecraftServer server, ResourceDimension dimension) {
		return currentServer == server ? INSTANCES.get(dimension) : null;
	}

	/** その次元（資源ワールド・資源ネザー）のもの。本 Mod の次元でなければ null。 */
	public static @Nullable ResourceWorldManager of(@Nullable Level level) {
		ResourceDimension d = ResourceDimension.of(level);
		if (d == null || !(level instanceof ServerLevel serverLevel)) {
			return null;
		}
		return get(serverLevel.getServer(), d);
	}

	/** 今のサーバーのもの全部。サーバーが動いていなければ空。 */
	public static Collection<ResourceWorldManager> all(MinecraftServer server) {
		return currentServer == server ? List.copyOf(INSTANCES.values()) : List.of();
	}

	/** tickServer の先頭から呼ぶ（MinecraftServerTickMixin）。 */
	public static void runQueue(MinecraftServer server) {
		if (currentServer == server) {
			sharedQueue.run();
		}
	}

	public MinecraftServer server() {
		return server;
	}

	public ResourceDimension dimension() {
		return dimension;
	}

	/** この次元の設定（資源ネザーなら nether で始まる項目）。 */
	public DimensionSettings settings() {
		return ConfigManager.get().settings(dimension);
	}

	public ResourceWorldState state() {
		return state;
	}

	public LevelTaskQueue queue() {
		return sharedQueue;
	}

	public EntryService entryService() {
		return entryService;
	}

	public StayTimer stayTimer() {
		return stayTimer;
	}

	public DeletionScheduler scheduler() {
		return scheduler;
	}

	/** 登録されている資源ワールド。無ければ null。 */
	public ServerLevel level() {
		return level;
	}

	public WorldStatus status() {
		return state.status;
	}

	/** 今の世代の削除タイミング。世代だけに日時を決めてあれば（expireAt）、設定に関係なくその日時に消す INTERVAL として扱う。 */
	public DeletionTiming timing() {
		return state.expireAt != null ? DeletionTiming.INTERVAL : settings().deletionTiming();
	}

	/** 今の世代の削除予定時刻（決まっていなければ 0）。 */
	public long plannedDeleteAt() {
		return state.expireAt != null ? state.expireAt : scheduler.computeDeleteAt(state.createdAt, settings());
	}

	/** 設定で使えるようになっているか（資源ネザーは netherEnabled）。 */
	public boolean enabled() {
		return settings().enabled();
	}

	/** 入場を受け付ける状態か（稼働中、または未生成）。 */
	public boolean acceptsEntry() {
		return state.status == WorldStatus.ACTIVE || state.status == WorldStatus.NONE;
	}

	// ---- 起動時の復元（詳細設計 8.4） ----

	private void restore() {
		SpareEarthConfig config = ConfigManager.get();
		DimensionSettings settings = config.settings(dimension);
		long now = System.currentTimeMillis();
		WorldStatus saved = state.status;

		if (saved == WorldStatus.ACTIVE || saved == WorldStatus.PENDING_DELETE) {
			state.deleteAt = plannedDeleteAt();
			boolean expired = (state.deleteAt > 0 && now >= state.deleteAt)
					|| timing() == DeletionTiming.ON_SERVER_STOP  // 停止時に削除できなかった（クラッシュ）
					|| !settings.enabled();                                         // 設定で使えなくなった
			if (expired) {
				AKSpareEarth.LOGGER.info("{} generation {} has expired. Deleting.", dimension.key().identifier(), state.generation);
				beginFolderDeletion();
				return;
			}
			state.status = WorldStatus.ACTIVE;  // PENDING_DELETE は予告を最初からやり直す
			state.setDirty();
			try {
				// 地形タイプは作ったときのもの（設定を変えても、今の世代はそのまま）
				TerrainPresets.Resolved terrain = resolveTerrain(state.terrainPreset);
				level = factory.create(server, dimension, terrain.stem(), state.seed, state.theme(), false);
				scheduler.onRestored();
				AKSpareEarth.LOGGER.info("Reopened {} generation {} (seed={}, terrain={})", dimension.key().identifier(),
						state.generation, state.seed, terrain.id());
			} catch (Exception e) {
				AKSpareEarth.LOGGER.error("Failed to reopen {}. Deleting it.", dimension.key().identifier(), e);
				level = null;
				beginFolderDeletion();
			}
			return;
		}

		// NONE / DELETING：フォルダが残っていれば削除する
		if (saved == WorldStatus.DELETING || Files.exists(directory())) {
			beginFolderDeletion();
		} else if (settings.enabled() && settings.regenerateImmediately()) {
			ensureCreated();
		}
	}

	// ---- 生成（詳細設計 8.2） ----

	/**
	 * 資源ワールドが無ければ作る。levels マップを変えるので、LevelTaskQueue を通して次の tick の先頭で作る。
	 * 同じ tick に何回呼んでも 1 回だけ作る。
	 */
	public CompletableFuture<ServerLevel> ensureCreated() {
		if (state.status == WorldStatus.ACTIVE && level != null) {
			return CompletableFuture.completedFuture(level);
		}
		if (creating != null) {
			return creating;
		}
		if (state.status != WorldStatus.NONE) {
			return CompletableFuture.failedFuture(new IllegalStateException(dimension + " is " + state.status));
		}
		if (!enabled()) {
			return CompletableFuture.failedFuture(new IllegalStateException(dimension + " is disabled"));
		}
		CompletableFuture<ServerLevel> future = new CompletableFuture<>();
		creating = future;
		sharedQueue.submit(() -> {
			try {
				future.complete(createNow());
			} catch (Exception e) {
				AKSpareEarth.LOGGER.error("Failed to create {}", dimension.key().identifier(), e);
				future.completeExceptionally(e);
			} finally {
				creating = null;
			}
		});
		return future;
	}

	private ServerLevel createNow() {
		if (state.status != WorldStatus.NONE) {
			throw new IllegalStateException(dimension + " is " + state.status);
		}
		SpareEarthConfig config = ConfigManager.get();
		long seed = state.nextSeed != null ? state.nextSeed : SeedGenerator.next(state.seed);
		WorldTheme theme = dimension == ResourceDimension.OVERWORLD ? WorldTheme.pick(config, ThreadLocalRandom.current()) : WorldTheme.NORMAL;
		TerrainPresets.Resolved terrain = resolveTerrain(theme.terrain() != null ? theme.terrain() : config.terrainPreset);
		if (theme.terrain() != null && !theme.terrain().equals(terrain.id().toString())) {
			theme = WorldTheme.NORMAL;  // データパックで外されているなど、その地形が使えない
		}
		state.nextSeed = null;
		state.generation++;
		state.seed = seed;
		state.createdAt = System.currentTimeMillis();
		state.deleteAt = scheduler.computeDeleteAt(state.createdAt, config.settings(dimension));
		state.spawnPos = null;
		state.returnPortal = null;
		state.customName = null;
		state.expireAt = null;
		state.stays.clear();
		state.terrainPreset = dimension == ResourceDimension.OVERWORLD ? terrain.id().toString() : null;
		state.theme = theme != WorldTheme.NORMAL ? theme.id() : null;
		state.status = WorldStatus.ACTIVE;
		state.setDirty();

		try {
			level = factory.create(server, dimension, terrain.stem(), seed, theme, true);
		} catch (RuntimeException e) {
			state.status = WorldStatus.NONE;
			state.setDirty();
			throw e;
		}
		scheduler.onCreated();

		AKSpareEarth.LOGGER.info("{} generation {} created (seed={}, terrain={}, theme={})", dimension.key().identifier(),
				state.generation, seed, terrain.id(), theme.id());
		broadcast(config.announceSeed
				? Messages.createdWithSeed(displayName(), seed)
				: Messages.created(displayName()));
		if (theme != WorldTheme.NORMAL) {
			broadcast(Messages.themeNotice(theme));
		}
		ApiBridge.created(this, level);
		return level;
	}

	/**
	 * 地形タイプを決める（詳細設計 4.7）。資源ワールドは preset（null なら標準）、資源ネザー・資源エンドは常に標準のもの。
	 */
	private TerrainPresets.Resolved resolveTerrain(@Nullable String preset) {
		return switch (dimension) {
			case OVERWORLD -> TerrainPresets.resolve(server.registryAccess(), preset);
			case NETHER -> new TerrainPresets.Resolved(Level.NETHER.identifier(),
					TerrainPresets.standard(server.registryAccess(), true));
			case END -> new TerrainPresets.Resolved(Level.END.identifier(), TerrainPresets.end(server.registryAccess()));
		};
	}

	// ---- 削除（詳細設計 8.1） ----

	/**
	 * 削除を始める。①中の全員を帰還ポイントへ → ②tick の外でアンロード → ③フォルダを非同期で削除。
	 *
	 * @return 始めたら true。すでに削除中・未生成なら false
	 */
	public boolean startDeletion() {
		if (state.status != WorldStatus.ACTIVE && state.status != WorldStatus.PENDING_DELETE) {
			return false;
		}
		if (level == null) {
			// 作成待ち。作り終わってから削除する
			if (creating != null) {
				creating.thenRun(() -> sharedQueue.submit(this::startDeletion));
				return true;
			}
			beginFolderDeletion();
			return true;
		}

		state.status = WorldStatus.DELETING;
		state.saveNow(server);
		scheduler.onDeletionStarted();

		ServerLevel target = level;
		for (ServerPlayer player : new ArrayList<>(target.players())) {
			entryService.leave(player, LeaveReason.WORLD_RESET);
		}

		sharedQueue.submit(() -> {
			// 帰還させたあとに入ってきた人（/tp など）がいれば、もう一度戻す
			for (ServerPlayer player : new ArrayList<>(target.players())) {
				entryService.leave(player, LeaveReason.WORLD_RESET);
			}
			try {
				factory.unload(server, target);
			} catch (IllegalStateException e) {
				AKSpareEarth.LOGGER.error("Failed to unload {}. Retrying next tick.", dimension.key().identifier(), e);
				sharedQueue.submit(() -> retryUnload(target));
				return;
			}
			level = null;
			beginFolderDeletion();
		});
		return true;
	}

	private void retryUnload(ServerLevel target) {
		for (ServerPlayer player : new ArrayList<>(target.players())) {
			// 死亡画面のままの人などを、むりやり外へ出す
			com.akf.sparearth.player.ForcedRespawn.respawn(player);
		}
		try {
			factory.unload(server, target);
		} catch (IllegalStateException e) {
			AKSpareEarth.LOGGER.error("Failed to unload {} again. It will be deleted on the next start.",
					dimension.key().identifier(), e);
			return;
		}
		level = null;
		beginFolderDeletion();
	}

	/** 状態を DELETING にしてフォルダを非同期で削除し、終わったら NONE にする。 */
	private void beginFolderDeletion() {
		long generation = state.generation;
		state.status = WorldStatus.DELETING;
		state.saveNow(server);
		DirectoryCleaner.deleteAsync(worldRoot(), directory()).whenComplete((ok, err) -> sharedQueue.submit(() -> {
			if (INSTANCES.get(dimension) != this) {
				return;  // サーバーが止まった
			}
			if (err != null || !Boolean.TRUE.equals(ok)) {
				AKSpareEarth.LOGGER.error("Failed to delete the {} folder. It will be deleted on the next start.",
						dimension.key().identifier(), err);
				return;  // DELETING のまま。次の起動時に削除する
			}
			finishDeletion(generation);
		}));
	}

	private void finishDeletion(long generation) {
		Component deletedName = displayName();  // NONE にする前の（消した世代の）名前
		ResourceWorldInfo deletedWorld = ApiBridge.info(this);
		state.status = WorldStatus.NONE;
		state.spawnPos = null;
		state.returnPortal = null;
		state.deleteAt = 0;
		state.expireAt = null;
		state.stays.clear();
		state.setDirty();
		if (generation > 0) {
			broadcast(Messages.deleted(deletedName));
			ApiBridge.deleted(this, deletedWorld);
		}
		DimensionSettings settings = settings();
		if (settings.enabled() && settings.regenerateImmediately()) {
			ensureCreated();
		}
	}

	/** 削除の予告を取り消す（/akspareearth reset cancel）。 */
	public boolean cancelPendingDeletion() {
		if (state.status != WorldStatus.PENDING_DELETE) {
			return false;
		}
		state.status = WorldStatus.ACTIVE;
		state.expireAt = null;  // 取り消したあとは設定どおりに戻す
		state.deleteAt = scheduler.nextDeleteAtAfterCancel(System.currentTimeMillis(), settings());
		state.setDirty();
		scheduler.onCancelled();
		return true;
	}

	// ---- 寿命（基本設計 7.2） ----

	/**
	 * 今の世代だけの、消える日時を決める。null なら設定 deletionTiming どおりに戻す。
	 *
	 * @return 今の世代が無ければ false
	 */
	public boolean setExpiry(@Nullable Long expireAt) {
		if (state.status != WorldStatus.ACTIVE && state.status != WorldStatus.PENDING_DELETE) {
			return false;
		}
		state.expireAt = expireAt;
		state.deleteAt = plannedDeleteAt();
		state.setDirty();
		scheduler.onConfigReloaded();
		return true;
	}

	/** 今の世代の寿命を延ばす。消える日時が無ければ今から数える。自動で消えない（MANUAL）なら何もしない。 */
	public boolean extendLife(long millis) {
		if (state.status != WorldStatus.ACTIVE && state.status != WorldStatus.PENDING_DELETE) {
			return false;
		}
		if (timing() == DeletionTiming.MANUAL) {
			return true;
		}
		long base = timing().isScheduled() ? state.deleteAt : System.currentTimeMillis();
		return setExpiry(base + millis);
	}

	// ---- tick・停止 ----

	/** END_SERVER_TICK から呼ぶ（全部の次元）。 */
	public static void tickAll(MinecraftServer server) {
		for (ResourceWorldManager m : all(server)) {
			m.tick();
		}
	}

	/**
	 * 削除の判定と滞在時間の判定を 1 秒に 1 回行う。
	 * LevelTaskQueue は MinecraftServerTickMixin が tickServer の先頭で実行する（一時停止中も動かすため）。
	 */
	private void tick() {
		if (++tickCounter >= 20) {
			tickCounter = 0;
			scheduler.tickSecond();
			stayTimer.tickSecond();
		}
	}

	/** SERVER_STOPPING（全部の次元）。 */
	public static void stoppingAll(MinecraftServer server) {
		for (ResourceWorldManager m : all(server)) {
			m.onServerStopping();
		}
		sharedQueue.clear();
	}

	/** SERVER_STOPPED（全部の次元）。 */
	public static void stoppedAll(MinecraftServer server) {
		for (ResourceWorldManager m : all(server)) {
			m.onServerStopped();
		}
		if (currentServer == server) {
			INSTANCES.clear();
			currentServer = null;
		}
		PlayerGuard.reset();
	}

	/** SERVER_STOPPING：中にいる人を帰還させ、削除モードなら DELETING にする（詳細設計 8.4）。 */
	private void onServerStopping() {
		stayTimer.clearAll();
		if (level != null) {
			for (ServerPlayer player : new ArrayList<>(level.players())) {
				entryService.leave(player, LeaveReason.SERVER_STOP);
			}
		}
		DeletionTiming timing = timing();
		boolean deleteOnStop = timing == DeletionTiming.ON_SERVER_STOP || timing == DeletionTiming.ON_EMPTY;
		if (deleteOnStop && (state.status == WorldStatus.ACTIVE || state.status == WorldStatus.PENDING_DELETE)) {
			state.status = WorldStatus.DELETING;
			state.setDirty();  // このあとのバニラの保存で書き込まれる
			if (level != null) {
				ResourceLevelExtension.of(level).akse$setDiscarding(true);
			}
		}
	}

	/** SERVER_STOPPED：DELETING ならフォルダを同期で削除する。 */
	private void onServerStopped() {
		if (state.status == WorldStatus.DELETING) {
			if (DirectoryCleaner.deleteNow(worldRoot(), directory())) {
				// 保存データはもう閉じているので書き込めない。次の起動時に DELETING → フォルダ無し → NONE になる
				AKSpareEarth.LOGGER.info("Deleted {} generation {} on server stop", dimension.key().identifier(),
						state.generation);
			}
		}
	}

	/** 設定を読み直したあとに呼ぶ（全部の次元。詳細設計 11.3）。 */
	public static void configReloadedAll(MinecraftServer server, SpareEarthConfig old) {
		for (ResourceWorldManager m : all(server)) {
			m.onConfigReloaded(old);
		}
		if (ConfigManager.get().disableJourneyMap && !old.disableJourneyMap) {
			JourneyMapCompat.requestApply();
		}
	}

	private void onConfigReloaded(SpareEarthConfig old) {
		DimensionSettings settings = settings();
		DimensionSettings before = old.settings(dimension);
		if (!settings.enabled()) {
			// 使えなくした：今の世代を削除する（中にいる人は帰還ポイントへ）
			if (before.enabled() && startDeletion()) {
				AKSpareEarth.LOGGER.info("{} was disabled. Deleting the current generation.", dimension.key().identifier());
			}
			stayTimer.clearAll();
			return;
		}
		if (state.status == WorldStatus.ACTIVE || state.status == WorldStatus.PENDING_DELETE) {
			state.deleteAt = plannedDeleteAt();
			state.setDirty();
			scheduler.onConfigReloaded();
		} else if (state.status == WorldStatus.NONE && !before.enabled() && settings.regenerateImmediately()) {
			ensureCreated();  // 使えるようにした
		}
		stayTimer.onConfigReload(before.stayLimitMinutes());
	}

	// ---- 名前 ----

	/**
	 * 資源ワールドの名前（メッセージに出すもの）。/akspareearth name の名前があればそれ、無ければ設定の worldName
	 * （資源ネザーは netherWorldName）。設定がデフォルトのままなら、見る人の言語で出る。未生成（NONE）なら名前の付いた世代が無いので「資源ワールド」「資源ネザー」。
	 */
	public Component displayName() {
		if (state.status == WorldStatus.NONE || state.generation <= 0) {
			return genericName();
		}
		if (state.customName != null) {
			return Component.literal(state.customName);
		}
		if (settings().worldName().equals(SpareEarthConfig.defaultWorldName(dimension))) {
			return Messages.numberedWorldName(dimension, state.generation);
		}
		return Component.literal(settings().formatWorldName(state.generation));
	}

	/** 世代に関係ない呼び名（「資源ワールド」「資源ネザー」）。 */
	public Component genericName() {
		return Messages.genericWorldName(dimension);
	}

	/** 今の世代の名前を付ける。null なら設定の worldName に戻す。名前を付けられる世代が無ければ false。 */
	public boolean rename(String name) {
		if (state.status != WorldStatus.ACTIVE && state.status != WorldStatus.PENDING_DELETE) {
			return false;
		}
		state.customName = name != null ? name.trim() : null;
		state.setDirty();
		return true;
	}

	// ---- 補助 ----

	public Path directory() {
		return factory.directoryOf(server, dimension.key());
	}

	private Path worldRoot() {
		return ((MinecraftServerAccessor) server).akse$getStorageSource().getLevelPath(LevelResource.ROOT);
	}

	/** 世代の作成・削除・予告を知らせる（詳細設計 9.2。ソロプレイでは本人＝全員）。 */
	public void broadcast(Component message) {
		server.getPlayerList().broadcastSystemMessage(message, false);
	}

	public List<ServerPlayer> playersInside() {
		return level != null ? new ArrayList<>(level.players()) : List.of();
	}
}
