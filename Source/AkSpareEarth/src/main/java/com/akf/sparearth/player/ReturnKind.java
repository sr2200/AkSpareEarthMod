package com.akf.sparearth.player;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

import java.util.Locale;

/** どの帰還ポイントに戻ったか（詳細設計 7.5）。 */
public enum ReturnKind implements StringRepresentable {
	/** 入場地点。 */
	ENTRY_POINT,
	/** プレイヤー個人のリスポーン地点。 */
	RESPAWN_POINT,
	/** ワールドのスポーン地点。 */
	WORLD_SPAWN;

	public static final Codec<ReturnKind> CODEC = StringRepresentable.fromEnum(ReturnKind::values);

	@Override
	public String getSerializedName() {
		return name().toLowerCase(Locale.ROOT);
	}
}
