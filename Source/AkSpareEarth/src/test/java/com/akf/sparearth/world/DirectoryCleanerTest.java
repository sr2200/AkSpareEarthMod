package com.akf.sparearth.world;

import com.akf.sparearth.ModConstants;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class DirectoryCleanerTest {
	@TempDir
	Path worldRoot;

	private Path base() {
		return worldRoot.resolve("dimensions").resolve(ModConstants.MOD_ID);
	}

	private Path makeTree(Path dir) throws IOException {
		Files.createDirectories(dir.resolve("region"));
		Files.writeString(dir.resolve("region").resolve("r.0.0.mca"), "data");
		Files.writeString(dir.resolve("level.dat"), "data");
		return dir;
	}

	@Test
	void isSafe() {
		assertTrue(DirectoryCleaner.isSafe(worldRoot, base().resolve("resource")));
		assertTrue(DirectoryCleaner.isSafe(worldRoot, base().resolve("resource_nether")));
		assertTrue(DirectoryCleaner.isSafe(worldRoot, base().resolve("resource").resolve("region")));
		// dimensions/ak_spare_earth そのもの・その外は消さない
		assertFalse(DirectoryCleaner.isSafe(worldRoot, base()));
		assertFalse(DirectoryCleaner.isSafe(worldRoot, worldRoot));
		assertFalse(DirectoryCleaner.isSafe(worldRoot, worldRoot.resolve("region")));
		assertFalse(DirectoryCleaner.isSafe(worldRoot, worldRoot.resolve("dimensions").resolve("minecraft").resolve("overworld")));
		assertFalse(DirectoryCleaner.isSafe(worldRoot, worldRoot.resolve("dimensions").resolve(ModConstants.MOD_ID + "_other")));
		// .. で抜け出すパス
		assertFalse(DirectoryCleaner.isSafe(worldRoot, base().resolve("resource").resolve("..").resolve("..")));
		assertFalse(DirectoryCleaner.isSafe(worldRoot, base().resolve("..").resolve("..").resolve("..")));
	}

	@Test
	void deleteNowRemovesTree() throws IOException {
		Path dir = makeTree(base().resolve("resource"));
		Path sibling = makeTree(base().resolve("resource_nether"));
		assertTrue(DirectoryCleaner.deleteNow(worldRoot, dir));
		assertFalse(Files.exists(dir));
		assertTrue(Files.exists(sibling.resolve("level.dat")), "ほかの次元は消さない");
	}

	@Test
	void deleteNowMissingDirectoryIsSuccess() {
		assertTrue(DirectoryCleaner.deleteNow(worldRoot, base().resolve("resource")));
	}

	@Test
	void deleteNowRefusesUnsafePath() throws IOException {
		Path outside = makeTree(worldRoot.resolve("region"));
		assertFalse(DirectoryCleaner.deleteNow(worldRoot, outside));
		assertTrue(Files.exists(outside.resolve("level.dat")));
	}

	@Test
	void deleteAsync() throws Exception {
		Path dir = makeTree(base().resolve("resource_end"));
		assertTrue(DirectoryCleaner.deleteAsync(worldRoot, dir).get(10, TimeUnit.SECONDS));
		assertFalse(Files.exists(dir));
	}
}
