package com.akf.sparearth.mixin;

import com.akf.sparearth.world.ResourceWorldManager;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BooleanSupplier;

/**
 * LevelTaskQueue を tickServer の先頭で実行する（詳細設計 4.6）。
 * 専用サーバーは誰もいない状態が続くと tick を止め（pause-when-empty）、END_SERVER_TICK が呼ばれなくなる。
 * tickServer の先頭は一時停止中も毎回通り、ワールドの tick の外なので、levels マップを変えても安全。
 */
@Mixin(MinecraftServer.class)
public abstract class MinecraftServerTickMixin {
	@Inject(method = "tickServer", at = @At("HEAD"))
	private void akse$runLevelTasks(BooleanSupplier hasTimeLeft, CallbackInfo ci) {
		ResourceWorldManager manager = ResourceWorldManager.get((MinecraftServer) (Object) this);
		if (manager != null) {
			manager.queue().run();
		}
	}
}
