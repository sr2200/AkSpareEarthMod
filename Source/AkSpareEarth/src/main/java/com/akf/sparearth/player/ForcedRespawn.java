package com.akf.sparearth.player;

import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;

/**
 * サーバーの都合でプレイヤーをリスポーンさせる（詳細設計 6.3・7.8.3・8.1）。
 * <p>
 * {@code PlayerList.respawn} は新しい ServerPlayer を作るが、通信側（{@code connection.player}）は差し替えない
 * （バニラでは呼ぶ側の {@code handleClientCommand} が差し替える）。そのまま使うと、以後のパケットやコマンドが
 * 死んだ古いプレイヤーのものとして扱われ、資源ワールドにいるままになる。ここを通して必ず差し替える。
 */
public final class ForcedRespawn {
	private ForcedRespawn() {
	}

	/**
	 * 死亡画面のままの人を、リスポーンボタンを押したのと同じ処理で生き返らせる。
	 * 生きている人は、エンドから戻るときと同じく、持ち物・経験値をすべて引き継いでリスポーン地点へ出す。
	 *
	 * @return 新しいプレイヤー（ログオフ済みなら元のプレイヤー）
	 */
	public static ServerPlayer respawn(ServerPlayer player) {
		if (player.hasDisconnected()) {
			return player;
		}
		ServerGamePacketListenerImpl connection = player.connection;
		if (player.isDeadOrDying()) {
			// バニラのリスポーンボタン（ハードコアの扱い・connection.player の差し替えも含む）
			connection.handleClientCommand(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
			return connection.player;
		}
		ServerPlayer respawned = player.level().getServer().getPlayerList()
				.respawn(player, true, Entity.RemovalReason.CHANGED_DIMENSION);
		connection.player = respawned;
		return respawned;
	}
}
