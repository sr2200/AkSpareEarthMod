package com.akf.sparearth.world;

import com.akf.sparearth.ModConstants;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * 本 Mod の使い捨ての次元の種類（詳細設計 2.3）。
 * 資源ワールド・資源ネザー・資源エンドは、世代・シード値・削除をそれぞれ別に管理する（ResourceWorldManager が 1 つずつ）。
 */
public enum ResourceDimension {
	/** 資源ワールド（標準のオーバーワールドの地形）。 */
	OVERWORLD(ModConstants.RESOURCE_LEVEL, "state", ""),
	/** 資源ネザー（標準のネザーの地形）。 */
	NETHER(ModConstants.RESOURCE_NETHER, "nether_state", "nether"),
	/** 資源エンド（標準のエンドの地形。エンダードラゴンはいない）。 */
	END(ModConstants.RESOURCE_END, "end_state", "end");

	private final ResourceKey<Level> key;
	private final String stateId;
	private final String commandName;

	ResourceDimension(ResourceKey<Level> key, String stateId, String commandName) {
		this.key = key;
		this.stateId = stateId;
		this.commandName = commandName;
	}

	public ResourceKey<Level> key() {
		return key;
	}

	/** 永続データ（data/ak_spare_earth/&lt;stateId&gt;.dat）の名前。資源ワールドは前の版と同じ state。 */
	public String stateId() {
		return stateId;
	}

	/** コマンドで次元を指定するときの言葉（資源ワールドは指定なし）。 */
	public String commandName() {
		return commandName;
	}

	public static @Nullable ResourceDimension of(@Nullable ResourceKey<Level> key) {
		if (key == null) {
			return null;
		}
		for (ResourceDimension d : values()) {
			if (d.key.equals(key)) {
				return d;
			}
		}
		return null;
	}

	public static @Nullable ResourceDimension of(@Nullable Level level) {
		return level != null ? of(level.dimension()) : null;
	}
}
