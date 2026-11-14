package com.akf.sparearth.mixin;

import com.akf.sparearth.ModConstants;
import com.akf.sparearth.config.ConfigManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.portal.TeleportTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** allowPortals = false なら、資源ワールドのネザーポータルに入っても移動しない（基本設計 12.2）。 */
@Mixin(NetherPortalBlock.class)
public abstract class NetherPortalBlockMixin {
	@Inject(method = "getPortalDestination", at = @At("HEAD"), cancellable = true)
	private void akse$blockInResourceWorld(ServerLevel level, Entity entity, BlockPos pos,
										   CallbackInfoReturnable<TeleportTransition> cir) {
		if (ModConstants.isResourceLevel(level) && !ConfigManager.get().allowPortals) {
			cir.setReturnValue(null);
		}
	}
}
