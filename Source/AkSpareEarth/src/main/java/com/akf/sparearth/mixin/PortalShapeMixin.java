package com.akf.sparearth.mixin;

import com.akf.sparearth.ModConstants;
import com.akf.sparearth.portal.PortalFrame;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.portal.PortalShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Optional;

/**
 * 火をつけたときに、黒曜石と本 Mod の素材が混ざった枠ではポータルを作らない（詳細設計 12.1）。
 * 枠として認める素材は、データパックのタグ minecraft:nether_portal_frame に足してある。
 * <p>
 * 資源エンド用の枠（左右が紫珀ブロック）は、エンド（と資源エンドの帰還用ポータル）でだけ作る。
 * エンドでは、資源エンド用の枠のほかは作らない（BaseFireBlockMixin でエンドでも火からポータルを作るようにしたため）。
 */
@Mixin(PortalShape.class)
public abstract class PortalShapeMixin {
	@ModifyReturnValue(method = "findEmptyPortalShape", at = @At("RETURN"))
	private static Optional<PortalShape> akse$rejectMixedFrame(Optional<PortalShape> original,
															   LevelAccessor level, BlockPos pos, Direction.Axis axis) {
		if (original.isEmpty()) {
			return original;
		}
		PortalFrame.Kind kind = PortalFrame.classify(level, original.get());
		if (kind == PortalFrame.Kind.MIXED) {
			return Optional.empty();
		}
		if (level instanceof Level l) {
			boolean inEnd = l.dimension() == Level.END;
			if (kind == PortalFrame.Kind.SPARE_END && !inEnd && l.dimension() != ModConstants.RESOURCE_END) {
				return Optional.empty();  // 資源エンド用の枠は、現世・ネザーでは作らない
			}
			if (inEnd && kind != PortalFrame.Kind.SPARE_END) {
				return Optional.empty();  // エンドでは、バニラどおり黒曜石のネザーポータルなどは作らない
			}
		}
		return original;
	}
}
