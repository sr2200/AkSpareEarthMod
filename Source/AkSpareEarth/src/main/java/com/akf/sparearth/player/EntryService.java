package com.akf.sparearth.player;

import com.akf.sparearth.AKSpareEarth;
import com.akf.sparearth.ModConstants;
import com.akf.sparearth.config.ConfigManager;
import com.akf.sparearth.config.SpareEarthConfig;
import com.akf.sparearth.data.ResourceWorldState;
import com.akf.sparearth.data.WorldStatus;
import com.akf.sparearth.portal.ReturnPortal;
import com.akf.sparearth.text.Messages;
import com.akf.sparearth.world.ResourceWorldManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.PlayerSpawnFinder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 入場・退出（詳細設計 6章）。コマンドとポータル（将来）の共通入口。
 * 権限の確認はコマンド側で行う。クールダウン・状態の確認・ワールドの生成・出現位置の決定はここで行う。
 */
public final class EntryService {
	/** 出現位置が見つからなかったときに足場を置く高さ（基本設計 4.1）。 */
	private static final int FALLBACK_Y = 100;
	/** 出現位置をずらすとき、ワールドボーダーから離す距離。 */
	private static final double SPREAD_BORDER_MARGIN = 32;

	private final ResourceWorldManager manager;
	/** 入場の準備中の人（二重に受け付けないため）。 */
	private final Set<UUID> pendingEntries = new HashSet<>();

	public EntryService(ResourceWorldManager manager) {
		this.manager = manager;
	}

	public boolean hasPendingEntries() {
		return !pendingEntries.isEmpty();
	}

	// ---- 入場（詳細設計 6.2） ----

	public EntryResult enter(ServerPlayer player, EntrySource source) {
		ResourceWorldState state = manager.state();
		SpareEarthConfig config = ConfigManager.get();
		UUID uuid = player.getUUID();

		if (ModConstants.isResourceLevel(player.level())) {
			player.sendSystemMessage(Messages.alreadyInside());
			return EntryResult.ALREADY_INSIDE;
		}
		if (pendingEntries.contains(uuid)) {
			player.sendSystemMessage(Messages.alreadyPreparing());
			return EntryResult.PREPARING;
		}
		if (!manager.acceptsEntry()) {
			player.sendSystemMessage(Messages.rebuilding());
			return EntryResult.DELETING;
		}
		long now = System.currentTimeMillis();
		Long last = state.lastEntry.get(uuid);
		if (config.enterCooldownSeconds > 0 && last != null) {
			long remainingMs = last + config.enterCooldownSeconds * 1000L - now;
			if (remainingMs > 0) {
				player.sendSystemMessage(Messages.cooldown((remainingMs + 999) / 1000));
				return EntryResult.COOLDOWN;
			}
		}

		pendingEntries.add(uuid);
		player.sendSystemMessage(Messages.preparing());

		CompletableFuture<ServerLevel> created = manager.ensureCreated();
		created.thenCompose(level -> {
			long generation = state.generation;
			return findSpawn(level).thenCompose(base -> spreadSpawn(level, base)
					.thenApply(pos -> new Prepared(level, generation, base, pos)));
		}).whenComplete((prepared, error) -> manager.queue().submit(() -> {
			pendingEntries.remove(uuid);
			if (error != null || prepared == null) {
				AKSpareEarth.LOGGER.error("Failed to prepare the resource world for {}", player.getName().getString(), error);
				ServerPlayer online = manager.server().getPlayerList().getPlayer(uuid);
				if (online != null) {
					online.sendSystemMessage(Messages.entryFailed());
				}
				return;
			}
			finishEnter(uuid, prepared);
		}));
		return EntryResult.OK;
	}

	/**
	 * @param base 決まった出現位置（帰還用ポータルの位置）
	 * @param pos  実際に出現させる位置（spawnSpreadRadius が 0 なら base と同じ）
	 */
	private record Prepared(ServerLevel level, long generation, Vec3 base, Vec3 pos) {
	}

	/**
	 * spawnSpreadRadius が 1 以上なら、決まった出現位置から最大その距離までずらした安全な地表を探す（基本設計 4.1）。
	 * ワールドボーダーの外にはしない。見つからなければ決まった出現位置にする。
	 */
	private CompletableFuture<Vec3> spreadSpawn(ServerLevel level, Vec3 base) {
		int radius = ConfigManager.get().spawnSpreadRadius;
		if (radius <= 0) {
			return CompletableFuture.completedFuture(base);
		}
		ThreadLocalRandom random = ThreadLocalRandom.current();
		double angle = random.nextDouble(Math.PI * 2);
		double distance = radius * Math.sqrt(random.nextDouble());  // 円の中で一様にする
		WorldBorder border = level.getWorldBorder();
		double margin = SPREAD_BORDER_MARGIN;
		double x = Math.clamp(base.x + Math.cos(angle) * distance, border.getMinX() + margin, border.getMaxX() - margin);
		double z = Math.clamp(base.z + Math.sin(angle) * distance, border.getMinZ() + margin, border.getMaxZ() - margin);
		BlockPos target = BlockPos.containing(x, level.getSeaLevel(), z);
		return PlayerSpawnFinder.findSpawn(level, target)
				.exceptionally(e -> {
					AKSpareEarth.LOGGER.warn("Could not find a spread spawn position near {}: {}", target, e.toString());
					return base;
				});
	}

	/** 出現位置。決まっていればそれを使い、無ければバニラの安全地点探しで探す（非同期）。 */
	private CompletableFuture<Vec3> findSpawn(ServerLevel level) {
		BlockPos saved = manager.state().spawnPos;
		if (saved != null) {
			return CompletableFuture.completedFuture(Vec3.atBottomCenterOf(saved));
		}
		return PlayerSpawnFinder.findSpawn(level, new BlockPos(0, level.getSeaLevel(), 0))
				.exceptionally(e -> {
					AKSpareEarth.LOGGER.warn("Could not find a spawn position in the resource world: {}", e.toString());
					return new Vec3(0.5, FALLBACK_Y, 0.5);
				});
	}

	/** サーバースレッド（tick の外）で、入場地点を記録して転送する。 */
	private void finishEnter(UUID uuid, Prepared prepared) {
		MinecraftServer server = manager.server();
		ResourceWorldState state = manager.state();
		ServerPlayer player = server.getPlayerList().getPlayer(uuid);
		if (player == null) {
			return;  // もうオンラインではない
		}
		// 待っている間に作り直されていないか
		if (state.status != WorldStatus.ACTIVE || state.generation != prepared.generation()
				|| manager.level() != prepared.level()) {
			player.sendSystemMessage(Messages.entryCancelledByReset());
			return;
		}
		if (!player.isAlive() || ModConstants.isResourceLevel(player.level())) {
			return;
		}

		ServerLevel level = prepared.level();
		Vec3 base = prepared.base();
		Vec3 pos = prepared.pos();
		boolean spread = !base.equals(pos);
		if (state.spawnPos == null) {
			ensureFooting(level, base);
			state.spawnPos = BlockPos.containing(base);
		}
		// 帰還用ポータルを決まった出現位置に作る（詳細設計 12.1）。世代ごとに 1 回だけ
		if (state.returnPortal == null) {
			state.returnPortal = ReturnPortal.build(level, state.spawnPos);
			state.setDirty();
		}
		ensureFooting(level, pos);

		if (player.isPassenger()) {
			player.stopRiding();
		}
		// 乗り物から降りたあとの、転送の直前の位置を記録する
		state.entryPoints.put(uuid, EntryPoint.of(player));
		state.lastEntry.put(uuid, System.currentTimeMillis());
		state.setDirty();

		player.teleport(new TeleportTransition(level, pos, Vec3.ZERO, player.getYRot(), player.getXRot(),
				TeleportTransition.DO_NOTHING));
		// 帰還用ポータルの中に出るので、一度ポータルから出るまで反応しないようにする
		player.setPortalCooldown();
		player.sendSystemMessage(Messages.enterNotice());
		if (spread && state.returnPortal != null) {
			BlockPos portal = state.returnPortal;
			player.sendSystemMessage(Messages.returnPortalHintAt(portal.getX(), portal.getY(), portal.getZ()));
		} else {
			player.sendSystemMessage(Messages.returnPortalHint());
		}
	}

	/** 足元が空気・液体なら、3×3 の石の足場を置く（基本設計 4.1 の 3）。 */
	private static void ensureFooting(ServerLevel level, Vec3 pos) {
		BlockPos feet = BlockPos.containing(pos);
		BlockPos below = feet.below();
		BlockState ground = level.getBlockState(below);
		if (!ground.isAir() && level.getFluidState(below).isEmpty()) {
			return;
		}
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				level.setBlockAndUpdate(below.offset(dx, 0, dz), Blocks.STONE.defaultBlockState());
				level.setBlockAndUpdate(feet.offset(dx, 0, dz), Blocks.AIR.defaultBlockState());
				level.setBlockAndUpdate(feet.offset(dx, 1, dz), Blocks.AIR.defaultBlockState());
			}
		}
	}

	// ---- 退出（詳細設計 6.3） ----

	/**
	 * 帰還ポイントへ戻す。資源ワールドにいないときは何もしない。
	 *
	 * @return 戻したら true
	 */
	public boolean leave(ServerPlayer player, LeaveReason reason) {
		if (!ModConstants.isResourceLevel(player.level())) {
			return false;
		}
		if (player.isDeadOrDying()) {
			if (reason == LeaveReason.WORLD_RESET) {
				// 死亡画面のままの人は、リスポーンさせて資源ワールドから出す（AFTER_RESPAWN で後片付けされる）
				ForcedRespawn.respawn(player);
				return true;
			}
			// ログオフ・停止などは第 2 層（ログイン時）に任せる
			return false;
		}
		if (player.isPassenger()) {
			player.stopRiding();  // 乗り物は資源ワールドに残す
		}

		ReturnDestination.Result result = ReturnDestination.of(player);
		ResourceWorldState state = manager.state();
		state.entryPoints.remove(player.getUUID());  // teleport より前に消す（イベントと二重にならないように）
		state.setDirty();

		player.teleport(result.transition());
		// 入場用ポータルの中に戻ったとき、すぐまた入ってしまわないようにする（詳細設計 12.1）。
		// ポータルの中にいる間はクールダウンが延び続けるので、一度ポータルから出るまで反応しない
		player.setPortalCooldown();

		if (reason.notifyOnNextLogin()) {
			state.pendingNotify.put(player.getUUID(), result.kind());
			state.setDirty();
		} else {
			player.sendSystemMessage(switch (reason) {
				case WORLD_RESET -> Messages.returnedByReset(result.kind());
				case TIME_LIMIT -> Messages.returnedByTimeLimit(ConfigManager.get().stayLimitMinutes, result.kind());
				default -> Messages.returned(result.kind());
			});
		}
		return true;
	}
}
