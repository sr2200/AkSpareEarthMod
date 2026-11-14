package com.akf.sparearth.data;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

import java.util.Locale;

/** 資源ワールドの状態（基本設計 5.1）。 */
public enum WorldStatus implements StringRepresentable {
	/** 未生成。 */
	NONE,
	/** 稼働中。 */
	ACTIVE,
	/** 削除待ち（予告中）。入場できない。 */
	PENDING_DELETE,
	/** 削除中。 */
	DELETING;

	public static final Codec<WorldStatus> CODEC = StringRepresentable.fromEnum(WorldStatus::values);

	@Override
	public String getSerializedName() {
		return name().toLowerCase(Locale.ROOT);
	}
}
