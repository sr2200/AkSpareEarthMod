package com.akf.sparearth.api;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** 知らせ。どれも変わったあとに、サーバースレッドで呼ぶ。 */
public final class SpareEarthEvents {
	private SpareEarthEvents() {
	}

	@FunctionalInterface
	public interface GenerationCreated {
		void onCreated(MinecraftServer server, ResourceWorldInfo world, ServerLevel level);
	}

	@FunctionalInterface
	public interface GenerationDeleted {
		/** @param world 消えた世代（state は DELETING） */
		void onDeleted(MinecraftServer server, ResourceWorldInfo world);
	}

	@FunctionalInterface
	public interface PlayerEntered {
		void onEntered(ServerPlayer player, ResourceWorldInfo world);
	}

	@FunctionalInterface
	public interface PlayerLeft {
		void onLeft(ServerPlayer player, ResourceWorldInfo world, ResourceLeaveReason reason);
	}

	/** 新しい世代を作った。ここで {@link SpareEarthApi#setExpiry} を呼ぶと、世代ごとに寿命を変えられる。 */
	public static final Event<GenerationCreated> GENERATION_CREATED = EventFactory.createArrayBacked(GenerationCreated.class,
			listeners -> (server, world, level) -> {
				for (GenerationCreated l : listeners) l.onCreated(server, world, level);
			});

	/**
	 * 世代が消えた。サーバーの停止と一緒に消えた時は、次の起動のあとに呼ぶ。同じ世代で 2 回呼ぶことがある。
	 * 本 Mod を外していた間などは届かないので、残るデータは世代番号も覚えて見比べること。
	 */
	public static final Event<GenerationDeleted> GENERATION_DELETED = EventFactory.createArrayBacked(GenerationDeleted.class,
			listeners -> (server, world) -> {
				for (GenerationDeleted l : listeners) l.onDeleted(server, world);
			});

	/** プレイヤーが入った（コマンド・ポータル・API・/tp など、どの入り方でも）。 */
	public static final Event<PlayerEntered> PLAYER_ENTERED = EventFactory.createArrayBacked(PlayerEntered.class,
			listeners -> (player, world) -> {
				for (PlayerEntered l : listeners) l.onEntered(player, world);
			});

	/** プレイヤーが出た。 */
	public static final Event<PlayerLeft> PLAYER_LEFT = EventFactory.createArrayBacked(PlayerLeft.class,
			listeners -> (player, world, reason) -> {
				for (PlayerLeft l : listeners) l.onLeft(player, world, reason);
			});
}
