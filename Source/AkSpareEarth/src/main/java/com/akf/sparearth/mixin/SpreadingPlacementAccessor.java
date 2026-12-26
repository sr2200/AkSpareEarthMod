package com.akf.sparearth.mixin;

import net.minecraft.world.level.levelgen.structure.placement.AbstractSpreadingStructurePlacement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Optional;

/** 構造物の配置の、公開されていない値（DenseStructures。詳細設計 4.8）。 */
@Mixin(AbstractSpreadingStructurePlacement.class)
public interface SpreadingPlacementAccessor {
	@Invoker("frequencyReductionMethod")
	AbstractSpreadingStructurePlacement.FrequencyReductionMethod akse$frequencyReductionMethod();

	@Invoker("frequency")
	float akse$frequency();

	@Invoker("salt")
	int akse$salt();

	@Invoker("exclusionZone")
	Optional<AbstractSpreadingStructurePlacement.ExclusionZone> akse$exclusionZone();
}
