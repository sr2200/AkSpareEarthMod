package com.akf.sparearth.client.portal;

import com.akf.sparearth.config.ConfigManager;
import com.akf.sparearth.portal.PortalFrame;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.Predicate;

/**
 * nether_portal のモデルを包み、本 Mod の枠の中にあるときだけ、灰色のテクスチャに差し替えて色を付ける（詳細設計 12.1）。
 * 資源ワールド行きは portalColor、資源ネザー行きは netherPortalColor。
 * 普通のネザーポータルはそのまま描く。
 */
public final class SparePortalModel extends WrapperBlockStateModel {
	private final TextureAtlasSprite from;
	private final TextureAtlasSprite to;

	public SparePortalModel(BlockStateModel wrapped, TextureAtlasSprite to) {
		super(wrapped);
		this.from = wrapped.particleMaterial().sprite();
		this.to = to;
	}

	@Override
	public void emitQuads(QuadEmitter emitter, BlockAndTintGetter level, BlockPos pos, BlockState state,
						  RandomSource random, Predicate<Direction> cullTest) {
		PortalFrame.Kind kind = PortalFrame.classifyAt(level, pos);
		if (!kind.isSpare()) {
			super.emitQuads(emitter, level, pos, state, random, cullTest);
			return;
		}
		int argb = 0xFF000000 | ConfigManager.get().portalRgb(kind.target());
		float fromWidth = from.getU1() - from.getU0();
		float fromHeight = from.getV1() - from.getV0();
		emitter.pushTransform(quad -> {
			for (int i = 0; i < 4; i++) {
				float u = (quad.u(i) - from.getU0()) / fromWidth;
				float v = (quad.v(i) - from.getV0()) / fromHeight;
				quad.uv(i, to.getU(u), to.getV(v));
				quad.color(i, argb);
			}
			return true;
		});
		try {
			super.emitQuads(emitter, level, pos, state, random, cullTest);
		} finally {
			emitter.popTransform();
		}
	}

	@Override
	public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
		// 位置（周りの枠）と設定で見た目が変わるので、本 Mod のポータルはキャッシュさせない
		if (PortalFrame.classifyAt(level, pos).isSpare()) {
			return null;
		}
		return super.createGeometryKey(level, pos, state, random);
	}
}
