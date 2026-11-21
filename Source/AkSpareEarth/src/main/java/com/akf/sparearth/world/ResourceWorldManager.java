package com.akf.sparearth.world;

import com.akf.sparearth.AKSpareEarth;
import com.akf.sparearth.ModConstants;
import com.akf.sparearth.compat.JourneyMapCompat;
import com.akf.sparearth.config.ConfigManager;
import com.akf.sparearth.config.DeletionTiming;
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
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * 資源ワールドのライフサイクル（基本設計 5章、詳細設計 8章）。サーバーごとに 1 つ。
 * サーバースレッドからだけ使う。
 */
public final class ResourceWorldManager {
	private static ResourceWorldManager instance;

	private final MinecraftServer server;
	private final ResourceWorldState state;
	private final WorldFactory factory = new VanillaWorldFactory();
	private final LevelTaskQueue queue = new LevelTaskQueue();
	private final EntryService entryService;
	private final StayTimer stayTimer;
	private final DeletionScheduler scheduler;

	private ServerLevel level;
	private CompletableFuture<ServerLevel> creating;
	private int tickCounter;

	private ResourceWorldManager(MinecraftServer server) {
		this.server = server;
		this.state = ResourceWorldState.get(server);
		this.entryService = new EntryService(this);
		this.stayTimer = new StayTimer(this);
		this.scheduler = new DeletionScheduler(this);
	}

	// ---- インスタンスの管理 ----

	/** SERVER_STARTED から呼ぶ。 */
	public static void start(MinecraftServer server) {
		PlayerGuard.reset();
		instance = new ResourceWorldManager(server);
		instance.restore();
	}

	/** 今のサーバーのもの。サーバーが動いていなければ null。 */
	public static ResourceWorldManager get() {
		return instance;
	}

	public static ResourceWorldManager get(MinecraftServer server) {
		ResourceWorldManager m = instance;
		return m != null && m.server == server ? m : null;
	}

	public MinecraftServer server() {
		return server;
	}

	public ResourceWorldState state() {
		return state;
	}

	public LevelTaskQueue queue() {
		return queue;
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

	/** 入場を受け付ける状態か（稼働中、または未生成）。 */
	public boolean acceptsEntry() {
		return state.status == WorldStatus.ACTIVE || state.status == WorldStatus.NONE;
	}

	// ---- 起動時の復元（詳細設計 8.4） ----

	private void restore() {
		SpareEarthConfig config = ConfigManager.get();
		long now = System.currentTimeMillis();
		WorldStatus saved = state.status;

		if (saved == WorldStatus.ACTIVE || saved == WorldStatus.PENDING_DELETE) {
			state.deleteAt = scheduler.computeDeleteAt(state.createdAt, config);
			boolean expired = (state.deleteAt > 0 && now >= state.deleteAt)
					|| config.deletionTiming == DeletionTiming.ON_SERVER_STOP;  // 停止時に削除できなかった（クラッシュ）
			if (expired) {
				AKSpareEarth.LOGGER.info("Resource world generation {} has expired. Deleting.", state.generation);
				beginFolderDeletion();
				return;
			}
			state.status = WorldStatus.ACTIVE;  // PENDING_DELETE は予告を最初からやり直す
			state.setDirty();
			try {
				level = factory.create(server, ModConstants.RESOURCE_LEVEL, state.seed, false);
				scheduler.onRestored();
				AKSpareEarth.LOGGER.info("Reopened resource world generation {} (seed={})", state.generation, state.seed);
			} catch (Exception e) {
				AKSpareEarth.LOGGER.error("Failed to reopen the resource world. Deleting it.", e);
				level = null;
				beginFolderDeletion();
			}
			return;
		}

		// NONE / DELETING：フォルダが残っていれば削除する
		if (saved == WorldStatus.DELETING || java.nio.file.Files.exists(directory())) {
			beginFolderDeletion();
		} else if (config.regenerateImmediately) {
			ensureCreated();
		}
	}

	// ---- 生成（詳細設計 8.2） ----

	/**
	 * 資源ワールドが無ければ作る。levels マップを変えるので、LevelTaskQueue を通して次の END_SERVER_TICK で作る。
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
			return CompletableFuture.failedFuture(new IllegalStateException("Resource world is " + state.status));
		}
		CompletableFuture<ServerLevel> future = new CompletableFuture<>();
		creating = future;
		queue.submit(() -> {
			try {
				future.complete(createNow());
			} catch (Exception e) {
				AKSpareEarth.LOGGER.error("Failed to create the resource world", e);
				future.completeExceptionally(e);
			} finally {
				creating = null;
			}
		});
		return future;
	}

	private ServerLevel createNow() {
		if (state.status != WorldStatus.NONE) {
			throw new IllegalStateException("Resource world is " + state.status);
		}
		SpareEarthConfig config = ConfigManager.get();
		long seed = state.nextSeed != null ? state.nextSeed : SeedGenerator.next(state.seed);
		state.nextSeed = null;
		state.generation++;
		state.seed = seed;
		state.createdAt = System.currentTimeMillis();
		state.deleteAt = scheduler.computeDeleteAt(state.createdAt, config);
		state.spawnPos = null;
		state.returnPortal = null;
		state.customName = null;
		state.status = WorldStatus.ACTIVE;
		state.setDirty();

		try {
			level = factory.create(server, ModConstants.RESOURCE_LEVEL, seed, true);
		} catch (RuntimeException e) {
			state.status = WorldStatus.NONE;
			state.setDirty();
			throw e;
		}
		scheduler.onCreated();

		AKSpareEarth.LOGGER.info("Resource world generation {} created (seed={})", state.generation, seed);
		broadcast(config.announceSeed
				? Messages.createdWithSeed(seed)
				: Messages.created());
		return level;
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
				creating.thenRun(() -> queue.submit(this::startDeletion));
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

		queue.submit(() -> {
			// 帰還させたあとに入ってきた人（/tp など）がいれば、もう一度戻す
			for (ServerPlayer player : new ArrayList<>(target.players())) {
				entryService.leave(player, LeaveReason.WORLD_RESET);
			}
			try {
				factory.unload(server, target);
			} catch (IllegalStateException e) {
				AKSpareEarth.LOGGER.error("Failed to unload the resource world. Retrying next tick.", e);
				queue.submit(() -> retryUnload(target));
				return;
			}
			level = null;
			beginFolderDeletion();
		});
		return true;
	}

	private void retryUnload(ServerLevel target) {
		for (ServerPlayer player : new ArrayList<>(target.players())) {
			// 死亡画面のままの人などを、むりやり現世へ出す
			com.akf.sparearth.player.ForcedRespawn.respawn(player);
		}
		try {
			factory.unload(server, target);
		} catch (IllegalStateException e) {
			AKSpareEarth.LOGGER.error("Failed to unload the resource world again. It will be deleted on the next start.", e);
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
		DirectoryCleaner.deleteAsync(worldRoot(), directory()).whenComplete((ok, err) -> queue.submit(() -> {
			if (instance != this) {
				return;  // サーバーが止まった
			}
			if (err != null || !Boolean.TRUE.equals(ok)) {
				AKSpareEarth.LOGGER.error("Failed to delete the resource world folder. It will be deleted on the next start.", err);
				return;  // DELETING のまま。次の起動時に削除する
			}
			finishDeletion(generation);
		}));
	}

	private void finishDeletion(long generation) {
		Component deletedName = displayName();  // NONE にする前の（消した世代の）名前
		state.status = WorldStatus.NONE;
		state.spawnPos = null;
		state.returnPortal = null;
		state.deleteAt = 0;
		state.setDirty();
		if (generation > 0) {
			broadcast(Messages.deleted(deletedName));
		}
		if (ConfigManager.get().regenerateImmediately) {
			ensureCreated();
		}
	}

	/** 削除の予告を取り消す（/akspareearth reset cancel）。 */
	public boolean cancelPendingDeletion() {
		if (state.status != WorldStatus.PENDING_DELETE) {
			return false;
		}
		state.status = WorldStatus.ACTIVE;
		state.deleteAt = scheduler.nextDeleteAtAfterCancel(System.currentTimeMillis(), ConfigManager.get());
		state.setDirty();
		scheduler.onCancelled();
		return true;
	}

	// ---- tick・停止 ----

	/**
	 * END_SERVER_TICK から呼ぶ。削除の判定と滞在時間の判定を 1 秒に 1 回行う。
	 * LevelTaskQueue は MinecraftServerTickMixin が tickServer の先頭で実行する（一時停止中も動かすため）。
	 */
	public void tick() {
		if (++tickCounter >= 20) {
			tickCounter = 0;
			scheduler.tickSecond();
			stayTimer.tickSecond();
		}
	}

	/** SERVER_STOPPING：中にいる人を帰還させ、削除モードなら DELETING にする（詳細設計 8.4）。 */
	public void onServerStopping() {
		stayTimer.clearAll();
		if (level != null) {
			for (ServerPlayer player : new ArrayList<>(level.players())) {
				entryService.leave(player, LeaveReason.SERVER_STOP);
			}
		}
		DeletionTiming timing = ConfigManager.get().deletionTiming;
		boolean deleteOnStop = timing == DeletionTiming.ON_SERVER_STOP || timing == DeletionTiming.ON_EMPTY;
		if (deleteOnStop && (state.status == WorldStatus.ACTIVE || state.status == WorldStatus.PENDING_DELETE)) {
			state.status = WorldStatus.DELETING;
			state.setDirty();  // このあとのバニラの保存で書き込まれる
			if (level != null) {
				ResourceLevelExtension.of(level).akse$setDiscarding(true);
			}
		}
		queue.clear();
	}

	/** SERVER_STOPPED：DELETING ならフォルダを同期で削除する。 */
	public void onServerStopped() {
		if (state.status == WorldStatus.DELETING) {
			if (DirectoryCleaner.deleteNow(worldRoot(), directory())) {
				// 保存データはもう閉じているので書き込めない。次の起動時に DELETING → フォルダ無し → NONE になる
				AKSpareEarth.LOGGER.info("Deleted resource world generation {} on server stop", state.generation);
			}
		}
		instance = null;
		PlayerGuard.reset();
	}

	/** 設定を読み直したあとに呼ぶ（詳細設計 11.3）。 */
	public void onConfigReloaded(SpareEarthConfig old) {
		SpareEarthConfig config = ConfigManager.get();
		if (state.status == WorldStatus.ACTIVE || state.status == WorldStatus.PENDING_DELETE) {
			state.deleteAt = scheduler.computeDeleteAt(state.createdAt, config);
			state.setDirty();
			scheduler.onConfigReloaded();
		}
		stayTimer.onConfigReload(old.stayLimitMinutes);
		if (config.disableJourneyMap && !old.disableJourneyMap) {
			JourneyMapCompat.requestApply();
		}
	}

	// ---- 名前 ----

	/**
	 * 資源ワールドの名前（メッセージに出すもの）。/akspareearth name の名前があればそれ、無ければ設定の worldName。
	 * 未生成（NONE）なら名前の付いた世代が無いので「資源ワールド」。
	 */
	public Component displayName() {
		if (state.status == WorldStatus.NONE || state.generation <= 0) {
			return Messages.genericWorldName();
		}
		String name = state.customName != null ? state.customName : ConfigManager.get().formatWorldName(state.generation);
		return Component.literal(name);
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
		return factory.directoryOf(server, ModConstants.RESOURCE_LEVEL);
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
