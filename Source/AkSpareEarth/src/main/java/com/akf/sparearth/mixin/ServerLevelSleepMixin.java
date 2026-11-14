package com.akf.sparearth.mixin;

import com.akf.sparearth.ModConstants;
import com.akf.sparearth.config.ConfigManager;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 資源ワールドでの睡眠（基本設計 12.1.1、詳細設計 7.6）。
 * sleepSkipsNight = true なら 1 人でも眠れたら朝にする。false なら朝にしない（寝ることはできる）。
 * 時間はサーバー全体で 1 つなので、現世も朝になる。
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelSleepMixin {
	@ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/server/players/SleepStatus;areEnoughSleeping(I)Z"))
	private boolean akse$enoughSleeping(boolean original) {
		ServerLevel self = (ServerLevel) (Object) this;
		if (!ModConstants.isResourceLevel(self)) {
			return original;
		}
		if (!ConfigManager.get().sleepSkipsNight) {
			return false;
		}
		for (ServerPlayer player : self.players()) {
			if (player.isSleeping()) {
				return true;
			}
		}
		return false;
	}

	@ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/server/players/SleepStatus;areEnoughDeepSleeping(ILjava/util/List;)Z"))
	private boolean akse$enoughDeepSleeping(boolean original) {
		ServerLevel self = (ServerLevel) (Object) this;
		if (!ModConstants.isResourceLevel(self)) {
			return original;
		}
		if (!ConfigManager.get().sleepSkipsNight) {
			return false;
		}
		for (ServerPlayer player : self.players()) {
			if (player.isSleepingLongEnough()) {
				return true;
			}
		}
		return false;
	}
}
