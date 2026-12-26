package com.akf.sparearth.world;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.feature.AbstractOreFeature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

import java.util.List;

/**
 * 鉱石を約 2 倍にする（世代のテーマ「鉱脈」「宝石」。詳細設計 4.8）。
 * 鉱石の置き方（高さ・大きさ・バイオーム）は変えず、対象の鉱石の配置を同じチャンクでもう 1 回行う（ChunkGeneratorMixin）。
 * 対象はブロックのタグで決めるので、データパックやほかの Mod が足した鉱石も、タグに入っていれば増える。
 */
public final class RichOres {
	private static final List<TagKey<Block>> VEINS = List.of(ores("coal"), ores("iron"), ores("copper"), ores("gold"));
	private static final List<TagKey<Block>> GEMS = List.of(ores("diamond"), ores("emerald"), ores("lapis"), ores("redstone"));

	private RichOres() {
	}

	private static TagKey<Block> ores(String name) {
		return TagKey.create(Registries.BLOCK, Identifier.withDefaultNamespace(name + "_ores"));
	}

	/** このテーマで増やす鉱石のタグ。増やさないテーマなら空。 */
	public static List<TagKey<Block>> of(WorldTheme theme) {
		return switch (theme) {
			case VEINS -> VEINS;
			case GEMS -> GEMS;
			case NORMAL, RUGGED, VAST, RUINS -> List.of();
		};
	}

	/** このテーマで、もう 1 回置く鉱石か。 */
	public static boolean doubles(WorldTheme theme, PlacedFeature placed) {
		List<TagKey<Block>> tags = of(theme);
		return !tags.isEmpty()
				&& placed.feature().value() instanceof AbstractOreFeature ore
				&& ore.targetStates().stream().anyMatch(r -> tags.stream().anyMatch(r.state()::is));
	}
}
