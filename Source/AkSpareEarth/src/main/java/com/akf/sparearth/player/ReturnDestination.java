package com.akf.sparearth.player;

import com.akf.sparearth.AKSpareEarth;
import com.akf.sparearth.ModConstants;
import com.akf.sparearth.data.ResourceWorldState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 帰還ポイントの計算（基本設計 8.2、詳細設計 7.5）。
 * 入場地点 → リスポーン地点 → ワールドのスポーン地点 の順に、使えるものを選ぶ。
 */
public final class ReturnDestination {
	public record Result(TeleportTransition transition, ReturnKind kind) {
	}

	private ReturnDestination() {
	}

	/** リスポーン地点から順に調べる（ログイン時の確認し直し。入場地点は使わない）。 */
	public static Result of(ServerPlayer player, ReturnKind from) {
		return of(player, null, from);
	}

	/**
	 * from の候補から順に調べる。
	 *
	 * @param state 入場地点を持っている次元（いま中にいる資源ワールド・資源ネザー）の永続データ。null なら入場地点を飛ばす
	 */
	public static Result of(ServerPlayer player, @Nullable ResourceWorldState state, ReturnKind from) {
		MinecraftServer server = player.level().getServer();

		// 1. 入場地点
		if (from == ReturnKind.ENTRY_POINT && state != null) {
			EntryPoint entry = state.entryPoints.get(player.getUUID());
			if (entry != null && !ModConstants.isResourceLevel(entry.dimension())) {
				ServerLevel level = server.getLevel(entry.dimension());
				if (level != null && isFree(level, player, entry.pos())) {
					return new Result(new TeleportTransition(level, entry.pos(), Vec3.ZERO,
							entry.yRot(), entry.xRot(), TeleportTransition.DO_NOTHING), ReturnKind.ENTRY_POINT);
				}
			}
		}

		// 2. プレイヤー個人のリスポーン地点（資源ワールドの中のものは使わない）
		if (from != ReturnKind.WORLD_SPAWN) {
			ServerPlayer.RespawnConfig config = player.getRespawnConfig();
			if (config != null && !ModConstants.isResourceLevel(config.respawnData().dimension())) {
				// false：アンカーの充電を減らさない
				TeleportTransition dest = player.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING);
				if (!dest.missingRespawnBlock() && !ModConstants.isResourceLevel(dest.newLevel())) {
					return new Result(dest, ReturnKind.RESPAWN_POINT);
				}
			}
		}

		// 3. ワールドのスポーン地点
		return new Result(worldSpawn(player), ReturnKind.WORLD_SPAWN);
	}

	/** ワールドのスポーン地点。資源ワールドに設定されていた場合は現世に置き換える。 */
	public static TeleportTransition worldSpawn(ServerPlayer player) {
		TeleportTransition dest = TeleportTransition.createDefault(player, TeleportTransition.DO_NOTHING);
		if (!ModConstants.isResourceLevel(dest.newLevel())) {
			return dest;
		}
		AKSpareEarth.LOGGER.warn("World spawn is set in the resource world. Using the overworld spawn instead.");
		ServerLevel over = player.level().getServer().overworld();
		BlockPos spawn = over.getRespawnData().pos();
		BlockPos ground = over.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn);
		return new TeleportTransition(over, Vec3.atBottomCenterOf(ground), Vec3.ZERO,
				over.getRespawnData().yaw(), over.getRespawnData().pitch(), TeleportTransition.DO_NOTHING);
	}

	/** その位置に立って、足と頭の位置がふさがっていないか。 */
	public static boolean isFree(ServerLevel level, ServerPlayer player, Vec3 pos) {
		level.getChunk(BlockPos.containing(pos));  // 読み込まれていなければ読み込む（同期）
		AABB box = player.getDimensions(Pose.STANDING).makeBoundingBox(pos);
		return level.noCollision(player, box);
	}
}
