package com.spmf.music;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MusicDownloadWorkerTest {

    private final MusicDownloadWorker worker =
            new MusicDownloadWorker();

    @Test
    void retriesTransientFailures() {
        assertTrue(
                worker.isRetryable(
                        new IllegalStateException(
                                "yt-dlp completed but no audio file was found"
                        )
                )
        );
        assertTrue(
                worker.isRetryable(
                        new IllegalStateException(
                                "HTTP Error 403: Forbidden"
                        )
                )
        );
        assertTrue(
                worker.isRetryable(
                        new RuntimeException(
                                "Unable to download webpage"
                        )
                )
        );
    }

    @Test
    void doesNotRetryPermanentFailures() {
        assertFalse(
                worker.isRetryable(
                        new IllegalStateException("Private video")
                )
        );
        assertFalse(
                worker.isRetryable(
                        new IllegalStateException(
                                "Requested format is not available"
                        )
                )
        );
        assertFalse(
                worker.isRetryable(
                        new IllegalStateException("HTTP Error 404")
                )
        );
        assertFalse(
                worker.isRetryable(
                        new IllegalStateException(
                                "Video has been removed"
                        )
                )
        );
    }

    @Test
    void doesNotRetryInterruptedFailures() {
        assertFalse(
                worker.isRetryable(
                        new InterruptedException("stop")
                )
        );
    }

    @Test
    void retriesFailuresWithoutMessage() {
        assertTrue(worker.isRetryable(new RuntimeException()));
    }
}
