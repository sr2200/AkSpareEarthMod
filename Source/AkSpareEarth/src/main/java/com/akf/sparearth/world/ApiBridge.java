package com.akf.sparearth.world;

import com.akf.sparearth.AKSpareEarth;
import com.akf.sparearth.api.ResourceEntryResult;
import com.akf.sparearth.api.ResourceLeaveReason;
import com.akf.sparearth.api.ResourceWorldInfo;
import com.akf.sparearth.api.ResourceWorldKind;
import com.akf.sparearth.api.SpareEarthEvents;
import com.akf.sparearth.data.ResourceWorldState;
import com.akf.sparearth.data.WorldStatus;
import com.akf.sparearth.player.EntryResult;
import com.akf.sparearth.player.LeaveReason;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

/**
 * 中のクラスと公開 API（api パッケージ）の橋渡し。
 * ほかの Mod の受け取り側が例外を出しても、生成・削除・転送を止めないように、ここで受けてログに出す。
 */
public final class ApiBridge {
	private ApiBridge() {
	}

	public static ResourceWorldInfo info(ResourceWorldManager m) {
		ResourceWorldState s = m.state();
		return new ResourceWorldInfo(ResourceWorldKind.valueOf(m.dimension().name()), m.dimension().key(), m.enabled(),
				state(s.status), s.generation, m.displayName(), s.createdAt, m.timing().isScheduled() ? s.deleteAt : 0,
				s.theme().id());
	}

	static ResourceWorldInfo.State state(WorldStatus status) {
		return switch (status) {
			case NONE -> ResourceWorldInfo.State.NONE;
			case ACTIVE -> ResourceWorldInfo.State.OPEN;
			case PENDING_DELETE -> ResourceWorldInfo.State.CLOSING;
			case DELETING -> ResourceWorldInfo.State.DELETING;
		};
	}

	public static ResourceEntryResult result(EntryResult result) {
		return switch (result) {
			case OK -> ResourceEntryResult.ENTERED;
			case ALREADY_INSIDE -> ResourceEntryResult.ALREADY_INSIDE;
			case PREPARING -> ResourceEntryResult.PREPARING;
			case DELETING -> ResourceEntryResult.CLOSED;
			case DISABLED -> ResourceEntryResult.DISABLED;
			case COOLDOWN -> ResourceEntryResult.COOLDOWN;
			case STAY_USED_UP -> ResourceEntryResult.STAY_USED_UP;
			case NO_PERMISSION, FAILED -> ResourceEntryResult.FAILED;
		};
	}

	/** @param reason null なら本 Mod を通らない移動（/tp など） */
	static ResourceLeaveReason reason(@Nullable LeaveReason reason) {
		return reason == null || reason == LeaveReason.API ? ResourceLeaveReason.OTHER : ResourceLeaveReason.valueOf(reason.name());
	}

	static void created(ResourceWorldManager m, ServerLevel level) {
		fire(() -> SpareEarthEvents.GENERATION_CREATED.invoker().onCreated(m.server(), info(m), level));
	}

	static void deleted(ResourceWorldManager m, ResourceWorldInfo world) {
		fire(() -> SpareEarthEvents.GENERATION_DELETED.invoker().onDeleted(m.server(), world));
	}

	public static void entered(ResourceWorldManager m, ServerPlayer player) {
		fire(() -> SpareEarthEvents.PLAYER_ENTERED.invoker().onEntered(player, info(m)));
	}

	public static void left(ResourceWorldManager m, ServerPlayer player, @Nullable LeaveReason reason) {
		fire(() -> SpareEarthEvents.PLAYER_LEFT.invoker().onLeft(player, info(m), reason(reason)));
	}

	public static void respawnedOutside(ResourceWorldManager m, ServerPlayer player) {
		fire(() -> SpareEarthEvents.PLAYER_LEFT.invoker().onLeft(player, info(m), ResourceLeaveReason.RESPAWN));
	}

	private static void fire(Runnable event) {
		try {
			event.run();
		} catch (RuntimeException e) {
			AKSpareEarth.LOGGER.error("A listener of the AK Spare Earth API failed", e);
		}
	}
}
