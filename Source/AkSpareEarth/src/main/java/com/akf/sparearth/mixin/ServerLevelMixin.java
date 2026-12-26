package com.akf.sparearth.mixin;

import com.akf.sparearth.world.ResourceLevelExtension;
import com.akf.sparearth.world.UnloadContext;
import com.akf.sparearth.world.WorldTheme;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProgressListener;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 資源ワールドのシード値の差し替え（詳細設計 4.3）と、破棄中の保存の取りやめ（4.4）。
 * 資源エンドでは、エンダードラゴンの戦いを作らない（4.2）。
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin implements ResourceLevelExtension {
	/**
	 * フィールド初期化子は親クラス（Level）のコンストラクタの直後に実行されるので、
	 * ServerChunkCache（ここで getSeed() が呼ばれる）の作成より先に値が入る。
	 * PENDING_SEED は WorldFactory.create の間だけ値が入っているので、バニラの次元では null になる。
	 */
	@Unique
	private Long akse$resourceSeed = ResourceLevelExtension.PENDING_SEED.get();

	@Unique
	private volatile boolean akse$discarding;

	/** 世代のテーマ（VanillaWorldFactory が、チャンクを生成する前に入れる）。 */
	@Unique
	private volatile WorldTheme akse$theme = WorldTheme.NORMAL;

	@Override
	public WorldTheme akse$theme() {
		return akse$theme;
	}

	@Override
	public void akse$setTheme(WorldTheme theme) {
		akse$theme = theme;
	}

	@Override
	public Long akse$resourceSeed() {
		return akse$resourceSeed;
	}

	@Override
	public boolean akse$isDiscarding() {
		return akse$discarding;
	}

	@Override
	public void akse$setDiscarding(boolean discarding) {
		akse$discarding = discarding;
	}

	/** 地形・鉱石・構造物の配置に使うシード値。 */
	@Inject(method = "getSeed", at = @At("HEAD"), cancellable = true)
	private void akse$getSeed(CallbackInfoReturnable<Long> cir) {
		Long seed = akse$resourceSeed;
		if (seed != null) {
			cir.setReturnValue(seed);
		}
	}

	/** コンストラクタで StructureCheck に渡すシード値。 */
	@ModifyExpressionValue(method = "<init>", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/levelgen/WorldOptions;seed()J"))
	private long akse$structureSeed(long original) {
		Long seed = akse$resourceSeed;
		return seed != null ? seed : original;
	}

	/**
	 * 本 Mod の次元ではエンダードラゴンの戦いを作らない。バニラはディメンションタイプ（エンドのもの）を見て作るので、
	 * 資源エンドにもドラゴン・帰還用のエンドポータル・エンドゲートウェイができてしまうため（基本設計 4.4）。
	 */
	@ModifyExpressionValue(method = "<init>", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/dimension/DimensionType;hasEnderDragonFight()Z"))
	private boolean akse$noDragonFight(boolean original) {
		return original && akse$resourceSeed == null;
	}

	/** 破棄中は自動保存・停止時の保存をしない（バニラは停止時に noSave を false に戻すため、自前のフラグで止める）。 */
	@Inject(method = "save", at = @At("HEAD"), cancellable = true)
	private void akse$skipSave(ProgressListener listener, boolean flush, boolean skipSave, CallbackInfo ci) {
		if (akse$discarding) {
			ci.cancel();
		}
	}

	/** 破棄中は、close() でエンティティを保存しない。 */
	@WrapOperation(method = "close", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/entity/PersistentEntitySectionManager;close()V"))
	private void akse$closeEntities(PersistentEntitySectionManager<?> manager, Operation<Void> original) {
		if (!akse$discarding) {
			original.call(manager);
			return;
		}
		UnloadContext.SKIP_ENTITY_SAVE.set(Boolean.TRUE);
		try {
			original.call(manager);
		} finally {
			UnloadContext.SKIP_ENTITY_SAVE.remove();
		}
	}
}
