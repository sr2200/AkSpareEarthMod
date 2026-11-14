package com.akf.sparearth;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/** Mod ID や資源ワールドのキーなどの定数。 */
public final class ModConstants {
	public static final String MOD_ID = "ak-spare-earth";

	/** 資源ワールドのディメンション ID。世代が変わっても同じ（基本設計 4章）。 */
	public static final ResourceKey<Level> RESOURCE_LEVEL =
			ResourceKey.create(Registries.DIMENSION, id("resource"));

	private ModConstants() {
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	public static boolean isResourceLevel(Level level) {
		return level != null && RESOURCE_LEVEL.equals(level.dimension());
	}

	public static boolean isResourceLevel(ResourceKey<Level> key) {
		return RESOURCE_LEVEL.equals(key);
	}
}
