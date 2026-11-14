package com.akf.sparearth.mixin;

import com.akf.sparearth.player.PlayerGuard;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.config.PrepareSpawnTask;
import net.minecraft.server.players.NameAndId;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 第 2 層：ログイン時に、保存された位置が資源ワールドなら置き換える（詳細設計 7.3）。
 * start() の中の loadPlayerData(...).map(...).flatMap(...).orElse(SavedPosition.EMPTY) の戻り値を受け取る。
 */
@Mixin(PrepareSpawnTask.class)
public abstract class PrepareSpawnTaskMixin {
	@Shadow
	@Final
	private MinecraftServer server;

	@Shadow
	@Final
	private NameAndId nameAndId;

	@ModifyExpressionValue(method = "start", at = @At(value = "INVOKE",
			target = "Ljava/util/Optional;orElse(Ljava/lang/Object;)Ljava/lang/Object;", ordinal = 0))
	private Object akse$relocate(Object original) {
		if (original instanceof ServerPlayer.SavedPosition saved) {
			return PlayerGuard.relocateOnLogin(server, nameAndId.id(), saved);
		}
		return original;
	}
}
