package com.akf.sparearth.mixin;

import com.akf.sparearth.portal.PortalFrame;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.portal.PortalShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Optional;

/**
 * 火をつけたときに、黒曜石と本 Mod の素材が混ざった枠ではポータルを作らない（詳細設計 12.1）。
 * 枠として認める素材は、データパックのタグ minecraft:nether_portal_frame に足してある。
 */
@Mixin(PortalShape.class)
public abstract class PortalShapeMixin {
	@ModifyReturnValue(method = "findEmptyPortalShape", at = @At("RETURN"))
	private static Optional<PortalShape> akse$rejectMixedFrame(Optional<PortalShape> original,
															   LevelAccessor level, BlockPos pos, Direction.Axis axis) {
		if (original.isPresent() && PortalFrame.classify(level, original.get()) == PortalFrame.Kind.MIXED) {
			return Optional.empty();
		}
		return original;
	}
}
