package com.akf.sparearth.portal;

import com.akf.sparearth.command.SpareEarthPermissions;
import com.akf.sparearth.config.ConfigManager;
import com.akf.sparearth.player.EntrySource;
import com.akf.sparearth.player.LeaveReason;
import com.akf.sparearth.text.Messages;
import com.akf.sparearth.world.ResourceDimension;
import com.akf.sparearth.world.ResourceWorldManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.List;

/**
 * 入場用ポータルに入ったときの処理（詳細設計 12.1）。
 * プレイヤーだけを入場させる。動物・アイテムなどはどこへも移動しない。
 */
public final class SparePortalEntry {
	private SparePortalEntry() {
	}

	/**
	 * @param target 枠の素材で決まる行き先（資源ワールド・資源ネザー）
	 */
	public static void onEnterPortal(ServerLevel level, Entity entity, ResourceDimension target) {
		// 乗り物ごと入った場合は、乗っているプレイヤーを移動させる（乗り物は残す）
		List<ServerPlayer> players = new ArrayList<>();
		if (entity instanceof ServerPlayer player) {
			players.add(player);
		}
		for (Entity passenger : entity.getIndirectPassengers()) {
			if (passenger instanceof ServerPlayer player) {
				players.add(player);
			}
		}
		// 資源ワールド・資源ネザーの中のポータル（帰還用ポータル）は、帰還ポイントへ戻す。
		// その中では火をつけてもポータルはできない（バニラは現世とネザーでだけ作る）ので、自動で作った帰還用ポータルだけが当たる
		ResourceWorldManager inside = ResourceWorldManager.of(level);
		if (inside != null) {
			for (ServerPlayer player : players) {
				inside.entryService().leave(player, LeaveReason.PORTAL);
			}
			return;
		}
		ResourceWorldManager manager = ResourceWorldManager.get(level.getServer(), target);
		if (manager == null) {
			return;
		}
		for (ServerPlayer player : players) {
			if (!SpareEarthPermissions.canEnter(player.createCommandSourceStack(), ConfigManager.get().enterPermissionLevel)) {
				player.sendSystemMessage(Messages.portalNoPermission(manager.displayName()));
				continue;
			}
			manager.entryService().enter(player, EntrySource.PORTAL);
		}
	}
}
