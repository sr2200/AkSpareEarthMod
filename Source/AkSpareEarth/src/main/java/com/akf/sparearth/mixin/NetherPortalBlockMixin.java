package com.akf.sparearth.mixin;

import com.akf.sparearth.ModConstants;
import com.akf.sparearth.config.ConfigManager;
import com.akf.sparearth.portal.PortalFrame;
import com.akf.sparearth.portal.SparePortalEntry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.portal.TeleportTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * ネザーポータルの行き先を変える。
 * <ul>
 *   <li>本 Mod の入場用ポータル：枠の素材に合わせて資源ワールド・資源ネザーへ入場する（詳細設計 12.1）。バニラの移動はしない</li>
 *   <li>素材が混ざった枠：どこへも移動しない</li>
 *   <li>allowPortals = false なら、資源ワールドのネザーポータルに入っても移動しない（基本設計 12.2）</li>
 * </ul>
 */
@Mixin(NetherPortalBlock.class)
public abstract class NetherPortalBlockMixin {
	@Inject(method = "getPortalDestination", at = @At("HEAD"), cancellable = true)
	private void akse$redirectDestination(ServerLevel level, Entity entity, BlockPos pos,
										  CallbackInfoReturnable<TeleportTransition> cir) {
		PortalFrame.Kind kind = PortalFrame.classifyAt(level, pos);
		if (kind.isSpare()) {
			SparePortalEntry.onEnterPortal(level, entity, kind.target());
			cir.setReturnValue(null);
			return;
		}
		if (kind == PortalFrame.Kind.MIXED) {
			cir.setReturnValue(null);
			return;
		}
		if (ModConstants.isResourceLevel(level) && !ConfigManager.get().allowPortals) {
			cir.setReturnValue(null);
		}
	}
}
