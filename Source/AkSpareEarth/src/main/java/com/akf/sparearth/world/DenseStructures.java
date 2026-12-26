package com.akf.sparearth.world;

import com.akf.sparearth.mixin.ChunkGeneratorStructureStateAccessor;
import com.akf.sparearth.mixin.SpreadingPlacementAccessor;
import net.minecraft.core.Holder;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;

import java.util.ArrayList;
import java.util.List;

/**
 * 構造物の間隔をつめて、数を約 2 倍にする（世代のテーマ「遺跡」。詳細設計 4.8）。
 * データパックの構造物セットは変えず、その次元が使う一覧だけを差し替える。構造物を探す処理（/locate など）も同じ一覧を見る。
 */
public final class DenseStructures {
	/** WorldFactory.create の間だけ、サーバースレッドで値が入っている（ResourceLevelExtension.PENDING_SEED と同じ使い方）。 */
	public static final ThreadLocal<Boolean> PENDING = new ThreadLocal<>();

	/** 間隔に掛ける割合。面積あたりの数は 1 / 0.7^2 で約 2 倍になる。 */
	private static final double FACTOR = 0.7;
	/** これより間隔が狭いもの（廃坑・埋もれた宝など、確率で決まるもの）は変えない。 */
	private static final int MIN_SPACING = 8;

	private DenseStructures() {
	}

	public static void apply(ChunkGeneratorStructureState state) {
		List<Holder<StructureSet>> sets = new ArrayList<>();
		for (Holder<StructureSet> holder : state.possibleStructureSets()) {
			sets.add(denser(holder));
		}
		((ChunkGeneratorStructureStateAccessor) state).akse$setPossibleStructureSets(List.copyOf(sets));
	}

	private static Holder<StructureSet> denser(Holder<StructureSet> holder) {
		StructureSet set = holder.value();
		// 種類を変えた配置（ほかの Mod が継承したもの）は、作り直すと元の動きが失われるので触らない
		if (set.placement().getClass() != RandomSpreadStructurePlacement.class) {
			return holder;
		}
		RandomSpreadStructurePlacement p = (RandomSpreadStructurePlacement) set.placement();
		if (p.spacing() < MIN_SPACING) {
			return holder;
		}
		int spacing = scaled(p.spacing());
		int separation = Math.min(scaled(p.separation()), spacing - 1);
		SpreadingPlacementAccessor a = (SpreadingPlacementAccessor) p;
		return Holder.direct(new StructureSet(set.structures(), new RandomSpreadStructurePlacement(p.locateOffset(),
				a.akse$frequencyReductionMethod(), a.akse$frequency(), a.akse$salt(), a.akse$exclusionZone(),
				spacing, separation, p.spreadType())));
	}

	static int scaled(int chunks) {
		return (int) Math.round(chunks * FACTOR);
	}
}
