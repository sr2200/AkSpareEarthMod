package com.akf.sparearth.mixin;

import com.akf.sparearth.world.ResourceLevelExtension;
import com.akf.sparearth.world.RichOres;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.placement.FeaturePlacer;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 「鉱脈」「宝石」の世代では、対象の鉱石をもう 1 回置く（RichOres。詳細設計 4.8）。
 * 乱数は配置ごとにシード値から決め直されるので、続きを使っても、ほかの配置は変わらない。
 */
@Mixin(ChunkGenerator.class)
public abstract class ChunkGeneratorMixin {
	@WrapOperation(method = "applyBiomeDecoration", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/levelgen/placement/FeaturePlacer;placeWithBiomeCheck(Lnet/minecraft/world/level/levelgen/placement/PlacedFeature;Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/BlockPos;)Z"))
	private boolean akse$richOres(FeaturePlacer placer, PlacedFeature feature, RandomSource random, BlockPos origin,
								  Operation<Boolean> original, @Local(argsOnly = true) WorldGenLevel level) {
		boolean placed = original.call(placer, feature, random, origin);
		if (RichOres.doubles(ResourceLevelExtension.of(level.getLevel()).akse$theme(), feature)) {
			placed |= original.call(placer, feature, random, origin);
		}
		return placed;
	}
}
