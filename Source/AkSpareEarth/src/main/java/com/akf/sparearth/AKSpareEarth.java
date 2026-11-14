package com.akf.sparearth;

import com.akf.sparearth.command.SpareEarthCommand;
import com.akf.sparearth.compat.JourneyMapCompat;
import com.akf.sparearth.config.ConfigManager;
import com.akf.sparearth.player.PlayerGuard;
import com.akf.sparearth.portal.ReturnPortal;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import com.akf.sparearth.world.ResourceWorldManager;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** エントリーポイント。設定の読み込みとイベントの登録（詳細設計 2.2）。 */
public class AKSpareEarth implements ModInitializer {
	public static final Logger LOGGER = LoggerFactory.getLogger(ModConstants.MOD_ID);

	@Override
	public void onInitialize() {
		ConfigManager.load();

		ServerLifecycleEvents.SERVER_STARTED.register(ResourceWorldManager::start);
		// JourneyMap が自分の SERVER_STARTED でサーバーを受け取ったあとに書き込む。
		// Mod の初期化の順番は決まっていないので、予約だけして、tick ごとに準備ができたかを確かめる（詳細設計 7.10）
		ServerLifecycleEvents.SERVER_STARTED.register(server -> JourneyMapCompat.requestApply());
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			JourneyMapCompat.reset();
			ResourceWorldManager manager = ResourceWorldManager.get(server);
			if (manager != null) {
				manager.onServerStopping();
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			ResourceWorldManager manager = ResourceWorldManager.get(server);
			if (manager != null) {
				manager.onServerStopped();
			}
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			JourneyMapCompat.tick();
			ResourceWorldManager manager = ResourceWorldManager.get(server);
			if (manager != null) {
				manager.tick();
			}
		});

		ServerPlayerEvents.LEAVE.register(PlayerGuard::onLeave);
		ServerPlayerEvents.JOIN.register(PlayerGuard::onJoin);
		ServerPlayerEvents.AFTER_RESPAWN.register(PlayerGuard::onRespawn);
		ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register(PlayerGuard::onChangeLevel);
		EntitySleepEvents.ALLOW_SETTING_SPAWN.register((player, pos) -> PlayerGuard.allowSettingSpawn(player));
		// 帰還用ポータルは掘れない（詳細設計 12.1）
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) ->
				!ReturnPortal.isProtected(level, pos));

		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) ->
				SpareEarthCommand.register(dispatcher));
	}
}
