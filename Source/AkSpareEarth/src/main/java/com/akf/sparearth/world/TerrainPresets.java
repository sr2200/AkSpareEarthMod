package com.akf.sparearth.world;

import com.akf.sparearth.AKSpareEarth;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.biome.TheEndBiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.DebugLevelSource;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

/**
 * 資源ワールドの地形タイプ（ワールドプリセット。詳細設計 4.7）。
 * 設定 terrainPreset の ID から、資源ワールドの LevelStem（ディメンションタイプと地形生成）を作る。
 * 資源ネザーは常に標準のネザー。
 */
public final class TerrainPresets {
	/** 標準の地形（minecraft:normal）。 */
	public static final Identifier DEFAULT = Identifier.withDefaultNamespace("normal");

	/** 使う地形タイプと、それから作った LevelStem。 */
	public record Resolved(Identifier id, LevelStem stem) {
	}

	private TerrainPresets() {
	}

	/**
	 * 資源ワールドの地形タイプを決める。使えない ID（無い・スーパーフラット・デバッグ・天井がある）なら、
	 * ログに警告を出して標準の地形にする。
	 */
	public static Resolved resolve(HolderLookup.Provider registries, @Nullable String requested) {
		Identifier id = requested != null ? Identifier.tryParse(requested.trim()) : null;
		if (id != null) {
			Optional<LevelStem> stem = overworldOf(registries, id);
			String problem = problem(id, stem);
			if (problem == null) {
				return new Resolved(id, stem.get());
			}
			AKSpareEarth.LOGGER.warn("Terrain preset '{}' cannot be used ({}). Using {}.", id, problem, DEFAULT);
		} else {
			AKSpareEarth.LOGGER.warn("Terrain preset '{}' is not a valid ID. Using {}.", requested, DEFAULT);
		}
		Optional<LevelStem> normal = overworldOf(registries, DEFAULT);
		if (problem(DEFAULT, normal) == null) {
			return new Resolved(DEFAULT, normal.get());
		}
		// minecraft:normal をデータパックで変えられた場合などの予備
		return new Resolved(DEFAULT, standard(registries, false));
	}

	/** 使えない理由（ログ用の英語）。使えれば null。設定を読み直したときの確認にも使う。 */
	public static @Nullable String check(HolderLookup.Provider registries, String requested) {
		Identifier id = Identifier.tryParse(requested.trim());
		if (id == null) {
			return "not a valid ID";
		}
		return problem(id, overworldOf(registries, id));
	}

	private static Optional<LevelStem> overworldOf(HolderLookup.Provider registries, Identifier id) {
		return registries.lookupOrThrow(Registries.WORLD_PRESET)
				.get(ResourceKey.create(Registries.WORLD_PRESET, id))
				.flatMap(holder -> holder.value().overworld());
	}

	private static @Nullable String problem(Identifier id, Optional<LevelStem> stem) {
		if (stem.isEmpty()) {
			return "no such world preset";
		}
		ChunkGenerator generator = stem.get().generator();
		if (generator instanceof FlatLevelSource) {
			return "superflat is not allowed";
		}
		if (generator instanceof DebugLevelSource) {
			return "debug is not allowed";
		}
		if (stem.get().type().value().hasCeiling()) {
			return "dimension types with a ceiling are not allowed";
		}
		return null;
	}

	/** 標準のオーバーワールド・ネザー（現世の地形設定は使わない）。 */
	public static LevelStem standard(HolderLookup.Provider registries, boolean nether) {
		Holder<DimensionType> type = registries.lookupOrThrow(Registries.DIMENSION_TYPE)
				.getOrThrow(nether ? BuiltinDimensionTypes.NETHER : BuiltinDimensionTypes.OVERWORLD);
		Holder<NoiseGeneratorSettings> noise = registries.lookupOrThrow(Registries.NOISE_SETTINGS)
				.getOrThrow(nether ? NoiseGeneratorSettings.NETHER : NoiseGeneratorSettings.OVERWORLD);
		Holder<MultiNoiseBiomeSourceParameterList> params = registries
				.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST)
				.getOrThrow(nether ? MultiNoiseBiomeSourceParameterLists.NETHER : MultiNoiseBiomeSourceParameterLists.OVERWORLD);
		return new LevelStem(type, new NoiseBasedChunkGenerator(MultiNoiseBiomeSource.createFromPreset(params), noise));
	}

	/**
	 * 標準のエンド（資源エンド。詳細設計 4.7）。地形生成はバニラのエンドと同じ（中央の島・外側の島・エンドシティ）。
	 * ディメンションタイプはバニラのエンドのものなので、エンダードラゴンの戦いを持つ設定になっているが、
	 * 資源エンドでは ServerLevelMixin で戦いを作らない。
	 */
	public static LevelStem end(HolderLookup.Provider registries) {
		Holder<DimensionType> type = registries.lookupOrThrow(Registries.DIMENSION_TYPE).getOrThrow(BuiltinDimensionTypes.END);
		Holder<NoiseGeneratorSettings> noise = registries.lookupOrThrow(Registries.NOISE_SETTINGS)
				.getOrThrow(NoiseGeneratorSettings.END);
		return new LevelStem(type, new NoiseBasedChunkGenerator(
				TheEndBiomeSource.create(registries.lookupOrThrow(Registries.BIOME)), noise));
	}

	/**
	 * 地形タイプの表示名。バニラのワールド作成画面と同じ翻訳キー（generator.minecraft.amplified など）を使うので、
	 * クライアントの言語で出る。キーが無ければ ID のまま。
	 */
	public static Component displayName(@Nullable String id) {
		Identifier parsed = id != null ? Identifier.tryParse(id) : null;
		if (parsed == null) {
			parsed = DEFAULT;
		}
		return Component.translatableWithFallback(parsed.toLanguageKey("generator"), parsed.toString());
	}
}
