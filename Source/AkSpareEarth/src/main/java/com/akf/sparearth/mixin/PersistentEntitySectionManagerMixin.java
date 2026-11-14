package com.akf.sparearth.mixin;

import com.akf.sparearth.world.UnloadContext;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 破棄中の資源ワールドを閉じるときに、エンティティを保存しない（詳細設計 4.4）。 */
@Mixin(PersistentEntitySectionManager.class)
public abstract class PersistentEntitySectionManagerMixin {
	@WrapWithCondition(method = "close", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/entity/PersistentEntitySectionManager;saveAll()V"))
	private boolean akse$skipSaveAll(PersistentEntitySectionManager<?> self) {
		return !UnloadContext.skipEntitySave();
	}
}
