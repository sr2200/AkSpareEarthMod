package com.akf.sparearth.mixin;

import com.akf.sparearth.world.ResourceLevelExtension;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 破棄中の資源ワールドを閉じるときに、チャンクを保存しない（詳細設計 4.4）。
 * バニラの ServerChunkCache.close() は noSave に関係なく、最初に save(true) を呼ぶ。
 */
@Mixin(ServerChunkCache.class)
public abstract class ServerChunkCacheMixin {
	@Shadow
	@Final
	private ServerLevel level;

	@WrapWithCondition(method = "close", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/server/level/ServerChunkCache;save(Z)V"))
	private boolean akse$skipSave(ServerChunkCache self, boolean flush) {
		return !ResourceLevelExtension.isDiscarding(level);
	}
}
