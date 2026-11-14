package com.akf.sparearth.mixin;

import com.akf.sparearth.ModConstants;
import com.akf.sparearth.player.PlayerGuard;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * ログイン時に、資源ワールドの乗り物とエンダーパールを読み込まない（詳細設計 7.3.1）。
 */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerLoadMixin {
	/** 第 2 層で位置を置き換えた人は、保存されていた乗り物（資源ワールドのもの）を持ち込ませない。 */
	@Inject(method = "loadAndSpawnParentVehicle", at = @At("HEAD"), cancellable = true)
	private void akse$skipVehicle(ValueInput input, CallbackInfo ci) {
		ServerPlayer self = (ServerPlayer) (Object) this;
		if (PlayerGuard.wasRelocatedOnLogin(self.getUUID())) {
			ci.cancel();
		}
	}

	/** 資源ワールドにあったエンダーパールは読み込まない（新しい世代に置かれてしまうため）。 */
	@Inject(method = "loadAndSpawnEnderPearl", at = @At("HEAD"), cancellable = true)
	private void akse$skipPearl(ValueInput input, CallbackInfo ci) {
		boolean inResource = input.read(ServerPlayer.ENDER_PEARL_DIMENSION_TAG, Level.RESOURCE_KEY_CODEC)
				.filter(ModConstants::isResourceLevel)
				.isPresent();
		if (inResource) {
			ci.cancel();
		}
	}
}
