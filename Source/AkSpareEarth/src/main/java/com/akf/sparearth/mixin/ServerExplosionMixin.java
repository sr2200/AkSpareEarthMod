package com.akf.sparearth.mixin;

import com.akf.sparearth.portal.ReturnPortal;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ServerExplosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import java.util.ArrayList;
import java.util.List;

/** 爆発で帰還用ポータルが壊れないようにする（詳細設計 12.1）。壊れる位置の一覧から除くので、アイテムも落ちない。 */
@Mixin(ServerExplosion.class)
public abstract class ServerExplosionMixin {
	@Shadow
	public abstract ServerLevel level();

	@ModifyReturnValue(method = "calculateExplodedPositions", at = @At("RETURN"))
	private List<BlockPos> akse$protectReturnPortal(List<BlockPos> original) {
		ServerLevel level = level();
		if (original.isEmpty() || original.stream().noneMatch(pos -> ReturnPortal.isProtected(level, pos))) {
			return original;
		}
		List<BlockPos> filtered = new ArrayList<>(original.size());
		for (BlockPos pos : original) {
			if (!ReturnPortal.isProtected(level, pos)) {
				filtered.add(pos);
			}
		}
		return filtered;
	}
}
