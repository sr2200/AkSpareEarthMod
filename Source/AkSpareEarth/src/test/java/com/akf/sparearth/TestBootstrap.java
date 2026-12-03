package com.akf.sparearth;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/** 単体テストで Minecraft のブロック・レジストリを使う前に呼ぶ。 */
public final class TestBootstrap {
	private TestBootstrap() {
	}

	public static synchronized void init() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}
}
