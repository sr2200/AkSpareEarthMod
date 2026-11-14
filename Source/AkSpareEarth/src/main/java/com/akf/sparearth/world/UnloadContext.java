package com.akf.sparearth.world;

/**
 * 破棄中の資源ワールドを close() するときに、エンティティの保存を止めるための目印（詳細設計 4.4）。
 * PersistentEntitySectionManager はどの次元のものかを知らないので、ServerLevel.close() の間だけ値を入れる。
 */
public final class UnloadContext {
	public static final ThreadLocal<Boolean> SKIP_ENTITY_SAVE = new ThreadLocal<>();

	private UnloadContext() {
	}

	public static boolean skipEntitySave() {
		return Boolean.TRUE.equals(SKIP_ENTITY_SAVE.get());
	}
}
