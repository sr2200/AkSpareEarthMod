package com.akf.sparearth.world;

import com.akf.sparearth.AKSpareEarth;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * levels マップを変える処理などを、ワールドの tick の外（tickServer の先頭。MinecraftServerTickMixin）で実行するための待ち行列（詳細設計 4.6）。
 * MinecraftServer.levels は tick の途中で変えると ConcurrentModificationException になる。
 * server.execute はサーバースレッドから呼ぶとその場で実行されることがあるので使わない。
 * 別スレッド（ワールド生成・フォルダ削除の完了）からも積めるようにしてある。
 */
public final class LevelTaskQueue {
	private final Queue<Runnable> tasks = new ConcurrentLinkedQueue<>();

	/** 次の tick の先頭で実行する。どのスレッドから呼んでもよい。 */
	public void submit(Runnable task) {
		tasks.add(task);
	}

	/** tickServer の先頭から呼ぶ。実行中に積まれた処理は次の tick に回す。 */
	public void run() {
		int count = tasks.size();
		for (int i = 0; i < count; i++) {
			Runnable task = tasks.poll();
			if (task == null) {
				break;
			}
			try {
				task.run();
			} catch (Exception e) {
				AKSpareEarth.LOGGER.error("Task failed", e);
			}
		}
	}

	public void clear() {
		tasks.clear();
	}
}
