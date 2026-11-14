package com.akf.sparearth.world;

import com.akf.sparearth.AKSpareEarth;
import com.akf.sparearth.ModConstants;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 資源ワールドのフォルダの削除（詳細設計 4.5）。 */
public final class DirectoryCleaner {
	private static final int RETRIES = 3;
	private static final long RETRY_WAIT_MS = 500;

	private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
		Thread thread = new Thread(r, "AK Spare Earth Cleaner");
		thread.setDaemon(true);
		return thread;
	});

	private DirectoryCleaner() {
	}

	/** 別スレッドで削除する。結果は「消せたか（もともと無い場合も true）」。 */
	public static CompletableFuture<Boolean> deleteAsync(Path worldRoot, Path dir) {
		return CompletableFuture.supplyAsync(() -> deleteNow(worldRoot, dir), EXECUTOR);
	}

	/** その場で削除する（SERVER_STOPPED などで使う）。消せたか（もともと無い場合も true）を返す。 */
	public static boolean deleteNow(Path worldRoot, Path dir) {
		if (!isSafe(worldRoot, dir)) {
			AKSpareEarth.LOGGER.error("Refusing to delete {}: not under {}/dimensions/{}", dir, worldRoot, ModConstants.MOD_ID);
			return false;
		}
		if (!Files.exists(dir)) {
			return true;
		}
		for (int attempt = 1; attempt <= RETRIES; attempt++) {
			try {
				deleteRecursively(dir);
				AKSpareEarth.LOGGER.info("Deleted {}", dir);
				return true;
			} catch (IOException e) {
				AKSpareEarth.LOGGER.warn("Failed to delete {} (attempt {}/{}): {}", dir, attempt, RETRIES, e.toString());
				if (attempt < RETRIES) {
					try {
						Thread.sleep(RETRY_WAIT_MS);
					} catch (InterruptedException ie) {
						Thread.currentThread().interrupt();
						return false;
					}
				}
			}
		}
		return false;
	}

	/** パスがワールドフォルダの中の dimensions/ak-spare-earth/ の下にあるか。 */
	static boolean isSafe(Path worldRoot, Path dir) {
		Path root = worldRoot.toAbsolutePath().normalize();
		Path base = root.resolve("dimensions").resolve(ModConstants.MOD_ID).normalize();
		Path target = dir.toAbsolutePath().normalize();
		return target.startsWith(base) && !target.equals(base);
	}

	private static void deleteRecursively(Path dir) throws IOException {
		Files.walkFileTree(dir, new SimpleFileVisitor<>() {
			@Override
			public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
				Files.delete(file);
				return FileVisitResult.CONTINUE;
			}

			@Override
			public FileVisitResult postVisitDirectory(Path d, IOException exc) throws IOException {
				if (exc != null) {
					throw exc;
				}
				Files.delete(d);
				return FileVisitResult.CONTINUE;
			}
		});
	}
}
