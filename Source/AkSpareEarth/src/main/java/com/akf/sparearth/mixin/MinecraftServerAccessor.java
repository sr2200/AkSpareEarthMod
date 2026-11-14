package com.akf.sparearth.mixin;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;
import java.util.concurrent.Executor;

/** MinecraftServer の private / protected フィールドを取る（詳細設計 3.1）。 */
@Mixin(MinecraftServer.class)
public interface MinecraftServerAccessor {
	@Accessor("levels")
	Map<ResourceKey<Level>, ServerLevel> akse$getLevels();

	@Accessor("storageSource")
	LevelStorageSource.LevelStorageAccess akse$getStorageSource();

	@Accessor("executor")
	Executor akse$getExecutor();
}
