package com.akf.sparearth.mixin;

import com.akf.sparearth.portal.ReturnPortal;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** ピストンで帰還用ポータルの枠を動かせないようにする（詳細設計 12.1）。 */
@Mixin(PistonBaseBlock.class)
public abstract class PistonBaseBlockMixin {
	@ModifyReturnValue(method = "isPushable", at = @At("RETURN"))
	private static boolean akse$protectReturnPortal(boolean original, BlockState state, Level level, BlockPos pos,
													Direction direction, boolean allowDestroy, Direction pistonFacing) {
		return original && !ReturnPortal.isProtected(level, pos);
	}
}
