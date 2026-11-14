package com.akf.sparearth.client.portal;

import com.akf.sparearth.ModConstants;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.world.level.block.Blocks;

/** 入場用ポータルの見た目（詳細設計 12.1「ポータルの色」）。クライアントだけで動く。 */
public final class SparePortalClient {
	/** 色を付けるための灰色のテクスチャ。 */
	private static final Material TEXTURE = new Material(ModConstants.id("block/resource_portal"));

	private SparePortalClient() {
	}

	public static void init() {
		ModelLoadingPlugin.register(context -> context.modifyBlockModelAfterBake().register((model, ctx) -> {
			if (!ctx.state().is(Blocks.NETHER_PORTAL)) {
				return model;
			}
			TextureAtlasSprite sprite = ctx.baker().materials().get(TEXTURE, () -> ModConstants.MOD_ID + " portal").sprite();
			return new SparePortalModel(model, sprite);
		}));
	}

	/** 色を変えたときに、読み込み済みのチャンクを描き直す。 */
	public static void redraw() {
		Minecraft mc = Minecraft.getInstance();
		mc.execute(() -> {
			if (mc.level != null) {
				mc.levelExtractor.allChanged();
			}
		});
	}
}
