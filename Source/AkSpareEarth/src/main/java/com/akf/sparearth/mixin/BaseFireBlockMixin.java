package com.akf.sparearth.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * バニラは、火からポータルを作るのを現世とネザーだけに限っている（inPortalDimension）。
 * 資源エンド用の入場用ポータル（左右が紫珀ブロック）をエンドで作れるように、エンドも認める（詳細設計 12.1）。
 * エンドで作れるのは資源エンド用の枠だけで、ほかの枠（黒曜石など）は PortalShapeMixin で断る。
 */
@Mixin(BaseFireBlock.class)
public abstract class BaseFireBlockMixin {
	@ModifyReturnValue(method = "inPortalDimension", at = @At("RETURN"))
	private static boolean akse$allowEnd(boolean original, Level level) {
		return original || level.dimension() == Level.END;
	}
}
