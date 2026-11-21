package com.akf.sparearth.mixin;

import com.akf.sparearth.ModConstants;
import com.akf.sparearth.config.ConfigManager;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 資源ネザーのリスポーンアンカーでリスポーン地点を設定させない（詳細設計 7.6）。
 * 資源ネザーはネザー型なので、バニラではアンカーが使える。ベッド（EntitySleepEvents.ALLOW_SETTING_SPAWN）と同じく、
 * allowSetRespawnInResourceWorld = false なら設定しない（充電・音は変えない）。
 */
@Mixin(RespawnAnchorBlock.class)
public abstract class RespawnAnchorBlockMixin {
	@WrapWithCondition(method = "useWithoutItem", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/server/level/ServerPlayer;setRespawnPosition(Lnet/minecraft/server/level/ServerPlayer$RespawnConfig;Z)V"))
	private boolean akse$blockInResourceLevel(ServerPlayer player, ServerPlayer.RespawnConfig config, boolean showMessage) {
		return !ModConstants.isResourceLevel(player.level()) || ConfigManager.get().allowSetRespawnInResourceWorld;
	}
}
