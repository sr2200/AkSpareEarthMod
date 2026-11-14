package com.akf.sparearth.portal;

import com.akf.sparearth.ModConstants;
import com.akf.sparearth.command.SpareEarthPermissions;
import com.akf.sparearth.config.ConfigManager;
import com.akf.sparearth.player.EntrySource;
import com.akf.sparearth.player.LeaveReason;
import com.akf.sparearth.text.Messages;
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

	public static void onEnterPortal(ServerLevel level, Entity entity) {
		ResourceWorldManager manager = ResourceWorldManager.get(level.getServer());
		if (manager == null) {
			return;
		}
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
		// 資源ワールドの中のポータル（帰還用ポータル）は、帰還ポイントへ戻す。
		// 資源ワールドの中では火をつけてもポータルはできない（バニラは現世とネザーでだけ作る）ので、自動で作った帰還用ポータルだけが当たる
		if (ModConstants.isResourceLevel(level)) {
			for (ServerPlayer player : players) {
				manager.entryService().leave(player, LeaveReason.PORTAL);
			}
			return;
		}
		for (ServerPlayer player : players) {
			if (!SpareEarthPermissions.canEnter(player.createCommandSourceStack(), ConfigManager.get().enterPermissionLevel)) {
				player.sendSystemMessage(Messages.portalNoPermission());
				continue;
			}
			manager.entryService().enter(player, EntrySource.PORTAL);
		}
	}
}
