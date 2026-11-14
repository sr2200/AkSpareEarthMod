package com.akf.sparearth.client.portal;

/**
 * 入場用ポータルの粒子の色（詳細設計 12.1）。
 * NetherPortalBlock.animateTick の間だけ色を立て、その間に作られた PortalParticle に色を付ける。
 * 粒子はクライアントのメインスレッドで、addParticle の中ですぐ作られる。
 */
public final class PortalParticleColor {
	/** 付ける色（0xRRGGBB）。-1 なら付けない。 */
	private static int current = -1;

	private PortalParticleColor() {
	}

	public static void begin(int rgb) {
		current = rgb;
	}

	public static void end() {
		current = -1;
	}

	public static int current() {
		return current;
	}
}
