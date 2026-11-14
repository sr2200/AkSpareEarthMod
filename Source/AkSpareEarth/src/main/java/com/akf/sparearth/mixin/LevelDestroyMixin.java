package com.akf.sparearth.mixin;

import com.akf.sparearth.portal.ReturnPortal;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * destroyBlock / removeBlock で帰還用ポータルが壊れないようにする（詳細設計 12.1）。
 * ウィザーなどのモブや、他の Mod がブロックを壊す場合に効く。
 */
@Mixin(Level.class)
public abstract class LevelDestroyMixin {
	@Inject(method = "destroyBlock(Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/entity/Entity;I)Z",
			at = @At("HEAD"), cancellable = true)
	private void akse$protectOnDestroy(BlockPos pos, boolean dropBlock, Entity breaker, int updateLimit,
									   CallbackInfoReturnable<Boolean> cir) {
		if (ReturnPortal.isProtected((Level) (Object) this, pos)) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "removeBlock", at = @At("HEAD"), cancellable = true)
	private void akse$protectOnRemove(BlockPos pos, boolean movedByPiston, CallbackInfoReturnable<Boolean> cir) {
		if (ReturnPortal.isProtected((Level) (Object) this, pos)) {
			cir.setReturnValue(false);
		}
	}
}
