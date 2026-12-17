package com.spmf.iptv;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IPTVCleanupSchedulerTest {

    @Test
    void removesStaleSessionsAndDeletesTheirFolders(@TempDir Path tempDir)
            throws Exception {
        Path staleFolder = tempDir.resolve("stale");
        Files.createDirectories(staleFolder);
        Files.writeString(staleFolder.resolve("playlist.m3u8"), "old");

        Path freshFolder = tempDir.resolve("fresh");
        Files.createDirectories(freshFolder);

        IPTVHLSSession stale = new IPTVHLSSession();
        stale.channelId = 1L;
        stale.folder = staleFolder.toFile();
        stale.lastAccess = Instant.now().minusSeconds(120);

        IPTVHLSSession fresh = new IPTVHLSSession();
        fresh.channelId = 2L;
        fresh.folder = freshFolder.toFile();
        fresh.lastAccess = Instant.now();

        IPTVHLSSessionManager manager = new IPTVHLSSessionManager();
        manager.put(stale);
        manager.put(fresh);

        new IPTVCleanupScheduler(manager).cleanup();

        assertNull(manager.get(1L));
        assertFalse(staleFolder.toFile().exists());
        assertNotNull(manager.get(2L));
        assertTrue(freshFolder.toFile().exists());
    }
}
