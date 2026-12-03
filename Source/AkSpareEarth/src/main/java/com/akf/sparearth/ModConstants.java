package com.akf.sparearth;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/** Mod ID や資源ワールドのキーなどの定数。 */
public final class ModConstants {
	public static final String MOD_ID = "ak_spare_earth";

	/** 資源ワールドのディメンション ID。世代が変わっても同じ（基本設計 4章）。 */
	public static final ResourceKey<Level> RESOURCE_LEVEL =
			ResourceKey.create(Registries.DIMENSION, id("resource"));

	/** 資源ネザーのディメンション ID。世代が変わっても同じ（基本設計 4.2）。 */
	public static final ResourceKey<Level> RESOURCE_NETHER =
			ResourceKey.create(Registries.DIMENSION, id("resource_nether"));

	/** 資源エンドのディメンション ID。世代が変わっても同じ（基本設計 4.4）。 */
	public static final ResourceKey<Level> RESOURCE_END =
			ResourceKey.create(Registries.DIMENSION, id("resource_end"));

	private ModConstants() {
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	/** 本 Mod の使い捨ての次元（資源ワールド・資源ネザー・資源エンド）のどれかか。 */
	public static boolean isResourceLevel(Level level) {
		return level != null && isResourceLevel(level.dimension());
	}

	/** 本 Mod の使い捨ての次元（資源ワールド・資源ネザー・資源エンド）のどれかか。 */
	public static boolean isResourceLevel(ResourceKey<Level> key) {
		return RESOURCE_LEVEL.equals(key) || RESOURCE_NETHER.equals(key) || RESOURCE_END.equals(key);
	}
}
