package com.akf.sparearth.player;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** 入場地点：資源ワールドに入る直前にいた場所と向き（基本設計 8.2）。 */
public record EntryPoint(ResourceKey<Level> dimension, Vec3 pos, float yRot, float xRot) {
	public static final Codec<EntryPoint> CODEC = RecordCodecBuilder.create(i -> i.group(
			Level.RESOURCE_KEY_CODEC.fieldOf("dimension").forGetter(EntryPoint::dimension),
			Vec3.CODEC.fieldOf("pos").forGetter(EntryPoint::pos),
			Codec.FLOAT.fieldOf("yRot").forGetter(EntryPoint::yRot),
			Codec.FLOAT.fieldOf("xRot").forGetter(EntryPoint::xRot)
	).apply(i, EntryPoint::new));

	public static EntryPoint of(ServerPlayer player) {
		return new EntryPoint(player.level().dimension(), player.position(), player.getYRot(), player.getXRot());
	}
}
