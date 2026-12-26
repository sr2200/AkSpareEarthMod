package com.akf.sparearth.mixin;

import com.akf.sparearth.world.DenseStructures;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 「遺跡」の世代では、構造物の間隔をつめる（DenseStructures。詳細設計 4.8）。 */
@Mixin(ChunkMap.class)
public abstract class ChunkMapMixin {
	@ModifyExpressionValue(method = "<init>", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/chunk/ChunkGenerator;createState(Lnet/minecraft/core/HolderLookup;Lnet/minecraft/world/level/levelgen/RandomState;J)Lnet/minecraft/world/level/chunk/ChunkGeneratorStructureState;"))
	private ChunkGeneratorStructureState akse$denseStructures(ChunkGeneratorStructureState state) {
		if (Boolean.TRUE.equals(DenseStructures.PENDING.get())) {
			DenseStructures.apply(state);
		}
		return state;
	}
}
