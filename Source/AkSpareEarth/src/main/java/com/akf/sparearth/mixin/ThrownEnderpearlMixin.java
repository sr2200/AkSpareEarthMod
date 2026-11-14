package com.akf.sparearth.mixin;

import com.akf.sparearth.ModConstants;
import com.akf.sparearth.text.Messages;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * エンダーパールで資源ワールドに入れないようにする（詳細設計 7.9）。
 * 資源ワールドで着地したパールの持ち主が資源ワールドの外にいれば、転送させない。
 * false を返すと、バニラの onHit はパールを消すだけで終わる。
 */
@Mixin(ThrownEnderpearl.class)
public abstract class ThrownEnderpearlMixin {
	@Inject(method = "isAllowedToTeleportOwner", at = @At("HEAD"), cancellable = true)
	private static void akse$blockEntryByPearl(Entity owner, Level level, CallbackInfoReturnable<Boolean> cir) {
		if (ModConstants.isResourceLevel(level) && !ModConstants.isResourceLevel(owner.level())) {
			if (owner instanceof ServerPlayer player) {
				player.sendSystemMessage(Messages.pearlBlocked());
			}
			cir.setReturnValue(false);
		}
	}
}
