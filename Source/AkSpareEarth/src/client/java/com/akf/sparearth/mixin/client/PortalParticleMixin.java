package com.akf.sparearth.mixin.client;

import com.akf.sparearth.client.portal.PortalParticleColor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.PortalParticle;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.concurrent.ThreadLocalRandom;

/** 入場用ポータルの粒子に portalColor の色を付ける。明るさはバニラと同じくばらつかせる（詳細設計 12.1）。 */
@Mixin(PortalParticle.class)
public abstract class PortalParticleMixin {
	@Inject(method = "<init>", at = @At("TAIL"))
	private void akse$applyColor(ClientLevel level, double x, double y, double z, double xd, double yd, double zd,
								 TextureAtlasSprite sprite, CallbackInfo ci) {
		int rgb = PortalParticleColor.current();
		if (rgb < 0) {
			return;
		}
		float brightness = ThreadLocalRandom.current().nextFloat() * 0.6F + 0.4F;
		float r = ((rgb >> 16) & 0xFF) / 255.0F;
		float g = ((rgb >> 8) & 0xFF) / 255.0F;
		float b = (rgb & 0xFF) / 255.0F;
		((SingleQuadParticle) (Object) this).setColor(r * brightness, g * brightness, b * brightness);
	}
}
