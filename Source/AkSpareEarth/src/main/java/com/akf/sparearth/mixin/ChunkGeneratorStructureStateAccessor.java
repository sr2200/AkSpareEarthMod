package com.akf.sparearth.mixin;

import net.minecraft.core.Holder;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/** その次元で使う構造物セットの一覧の差し替え（DenseStructures。詳細設計 4.8）。 */
@Mixin(ChunkGeneratorStructureState.class)
public interface ChunkGeneratorStructureStateAccessor {
	@Mutable
	@Accessor("possibleStructureSets")
	void akse$setPossibleStructureSets(List<Holder<StructureSet>> sets);
}
