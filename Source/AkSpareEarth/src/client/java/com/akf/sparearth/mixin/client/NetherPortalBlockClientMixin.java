package com.akf.sparearth.mixin.client;

import com.akf.sparearth.client.portal.PortalParticleColor;
import com.akf.sparearth.config.ConfigManager;
import com.akf.sparearth.portal.PortalFrame;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 入場用ポータルから出る粒子の色を portalColor（資源ネザー行きは netherPortalColor）にする（詳細設計 12.1）。 */
@Mixin(NetherPortalBlock.class)
public abstract class NetherPortalBlockClientMixin {
	@Inject(method = "animateTick", at = @At("HEAD"))
	private void akse$beginColor(BlockState state, Level level, BlockPos pos, RandomSource random, CallbackInfo ci) {
		if (level.isClientSide()) {
			PortalFrame.Kind kind = PortalFrame.classifyAt(level, pos);
			if (kind.isSpare()) {
				PortalParticleColor.begin(ConfigManager.get().portalRgb(kind.target()));
			}
		}
	}

	@Inject(method = "animateTick", at = @At("RETURN"))
	private void akse$endColor(BlockState state, Level level, BlockPos pos, RandomSource random, CallbackInfo ci) {
		PortalParticleColor.end();
	}
}
