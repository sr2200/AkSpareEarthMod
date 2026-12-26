package com.akf.sparearth.api;

import com.akf.sparearth.ModConstants;
import com.akf.sparearth.player.EntryResult;
import com.akf.sparearth.player.EntrySource;
import com.akf.sparearth.player.LeaveReason;
import com.akf.sparearth.world.ApiBridge;
import com.akf.sparearth.world.ResourceDimension;
import com.akf.sparearth.world.ResourceWorldManager;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/** ほかの Mod から資源ワールドを調べる・動かす入口。サーバースレッドから呼ぶ。 */
public final class SpareEarthApi {
	/** API の版。足した時に上げる。 */
	public static final int VERSION = 1;

	private SpareEarthApi() {
	}

	// ---- 調べる ----

	/** 本 Mod の使い捨ての次元（資源ワールド・資源ネザー・資源エンド）か。 */
	public static boolean isResourceLevel(ResourceKey<Level> dimension) {
		return ModConstants.isResourceLevel(dimension);
	}

	/** その種類の今の状態。サーバーの起動が終わる前・停止したあとは空。 */
	public static Optional<ResourceWorldInfo> info(MinecraftServer server, ResourceWorldKind kind) {
		return Optional.ofNullable(manager(server, kind)).map(ApiBridge::info);
	}

	/** その次元の今の状態。本 Mod の次元でなければ空。 */
	public static Optional<ResourceWorldInfo> info(MinecraftServer server, ResourceKey<Level> dimension) {
		ResourceDimension d = ResourceDimension.of(dimension);
		return d == null ? Optional.empty() : info(server, ResourceWorldKind.valueOf(d.name()));
	}

	// ---- 世代の寿命 ----

	/**
	 * 今の世代が消える日時を決める。設定 deletionTiming より優先し、その日時まで消えなくなる（reset コマンドでは消える）。
	 * 次の世代には引き継がない。
	 *
	 * @param expiresAt エポックミリ秒。0 以下なら設定どおりに戻す
	 * @return 今の世代が無ければ false
	 */
	public static boolean setExpiry(MinecraftServer server, ResourceWorldKind kind, long expiresAt) {
		ResourceWorldManager m = manager(server, kind);
		return m != null && m.setExpiry(expiresAt > 0 ? expiresAt : null);
	}

	/**
	 * 今の世代の寿命を延ばす。消える日時が決まっていなければ（ON_EMPTY など）、今から time のあとまで残す。
	 * MANUAL（自動では消えない）なら何も変えない。
	 *
	 * @return 今の世代が無ければ false
	 */
	public static boolean extendLife(MinecraftServer server, ResourceWorldKind kind, Duration time) {
		ResourceWorldManager m = manager(server, kind);
		return m != null && m.extendLife(time.toMillis());
	}

	// ---- 滞在時間 ----

	/** 今の世代に、あとどれだけいられるか。外にいる人にも使える。制限が無い人・世代が無い時は空。 */
	public static Optional<Duration> remainingStay(ServerPlayer player, ResourceWorldKind kind) {
		ResourceWorldManager m = manager(player.level().getServer(), kind);
		long ms = m == null ? -1 : m.stayTimer().availableMs(player);
		return ms < 0 ? Optional.empty() : Optional.of(Duration.ofMillis(ms));
	}

	/**
	 * 今の世代にいられる時間を延ばす（負の値なら縮める）。外にいる人にも使える。次の世代には引き継がない。
	 *
	 * @return 今の世代が無い・滞在時間に制限が無いなら false
	 */
	public static boolean extendStay(ServerPlayer player, ResourceWorldKind kind, Duration time) {
		ResourceWorldManager m = manager(player.level().getServer(), kind);
		return m != null && m.stayTimer().extend(player, time.toMillis());
	}

	// ---- 出入り ----

	/** {@link #enter(ServerPlayer, ResourceWorldKind, Duration)} と同じ。滞在時間は足さない。 */
	public static CompletableFuture<ResourceEntryResult> enter(ServerPlayer player, ResourceWorldKind kind) {
		return enter(player, kind, Duration.ZERO);
	}

	/**
	 * 資源ワールドへ入れる。世代が無ければ作る。入れない理由はプレイヤーのチャットに出す。
	 * 結果は、入り終わったあと（ふつうは数秒後）にサーバースレッドで届く。代金などは ENTERED が届いてから受け取ること
	 * （待っている間にサーバーが止まると、何も届かない）。権限（enterPermissionLevel）は確かめない。
	 *
	 * @param extraStay 入れた時に、この世代の滞在時間へ足す時間
	 */
	public static CompletableFuture<ResourceEntryResult> enter(ServerPlayer player, ResourceWorldKind kind, Duration extraStay) {
		ResourceWorldManager m = manager(player.level().getServer(), kind);
		if (m == null) {
			return CompletableFuture.completedFuture(ResourceEntryResult.FAILED);
		}
		CompletableFuture<EntryResult> done = new CompletableFuture<>();
		m.entryService().enter(player, EntrySource.API, Math.max(0, extraStay.toMillis()), done);
		return done.thenApply(ApiBridge::result);
	}

	/** 資源ワールドの中の人を、入った場所へ戻す。中にいない・死亡画面なら false。 */
	public static boolean leave(ServerPlayer player) {
		ResourceWorldManager m = ResourceWorldManager.of(player.level());
		return m != null && m.entryService().leave(player, LeaveReason.API);
	}

	private static ResourceWorldManager manager(MinecraftServer server, ResourceWorldKind kind) {
		return ResourceWorldManager.get(server, ResourceDimension.valueOf(kind.name()));
	}
}
