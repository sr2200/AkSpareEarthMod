package com.akf.sparearth.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.portal.PortalShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** ポータルの形（左下・右向き・幅・高さ）を読む（詳細設計 12.1）。 */
@Mixin(PortalShape.class)
public interface PortalShapeAccessor {
	@Accessor("bottomLeft")
	BlockPos akse$bottomLeft();

	@Accessor("rightDir")
	Direction akse$rightDir();

	@Accessor("width")
	int akse$width();

	@Accessor("height")
	int akse$height();
}
