package com.akf.sparearth.mixin;

import com.akf.sparearth.world.ResourceDimension;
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
 * 資源ワールド・資源ネザーで着地したパールの持ち主がその次元の外にいれば、転送させない。
 * false を返すと、バニラの onHit はパールを消すだけで終わる。
 */
@Mixin(ThrownEnderpearl.class)
public abstract class ThrownEnderpearlMixin {
	@Inject(method = "isAllowedToTeleportOwner", at = @At("HEAD"), cancellable = true)
	private static void akse$blockEntryByPearl(Entity owner, Level level, CallbackInfoReturnable<Boolean> cir) {
		ResourceDimension landing = ResourceDimension.of(level);
		if (landing != null && !landing.key().equals(owner.level().dimension())) {
			if (owner instanceof ServerPlayer player) {
				player.sendSystemMessage(Messages.pearlBlocked(Messages.nameOf(landing)));
			}
			cir.setReturnValue(false);
		}
	}
}
