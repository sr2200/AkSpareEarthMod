package com.akf.sparearth.text;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MessagesTest {
	@Test
	void formatDuration() {
		assertEquals("00:00", Messages.formatDuration(0));
		assertEquals("00:59", Messages.formatDuration(59));
		assertEquals("01:00", Messages.formatDuration(60));
		assertEquals("59:59", Messages.formatDuration(3599));
		assertEquals("1:00:00", Messages.formatDuration(3600));
		assertEquals("1:30:05", Messages.formatDuration(5405));
		assertEquals("24:00:00", Messages.formatDuration(86400));
		assertEquals("00:00", Messages.formatDuration(-5), "負の値は 0");
	}

	@Test
	void formatWarning() {
		assertWarning(Messages.formatWarning(300), "duration.minutes", 5L);
		assertWarning(Messages.formatWarning(60), "duration.minutes", 1L);
		assertWarning(Messages.formatWarning(30), "duration.seconds", 30L);
		assertWarning(Messages.formatWarning(90), "duration.seconds", 90L);
		assertWarning(Messages.formatWarning(1), "duration.seconds", 1L);
	}

	private static void assertWarning(Component c, String key, long value) {
		TranslatableContents t = assertInstanceOf(TranslatableContents.class, c.getContents());
		assertEquals("message.ak_spare_earth." + key, t.getKey());
		assertArrayEquals(new Object[]{value}, t.getArgs());
	}
}
