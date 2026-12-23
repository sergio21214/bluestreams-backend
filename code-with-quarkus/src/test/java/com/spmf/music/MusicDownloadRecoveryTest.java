package com.spmf.music;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

@QuarkusTest
class MusicDownloadRecoveryTest {

    @Inject
    MusicDownloadService downloadService;

    @BeforeEach
    @AfterEach
    void cleanJobs() {
        QuarkusTransaction.requiringNew().run(() -> MusicDownloadJob.deleteAll());
    }

    @Test
    void requeuesInterruptedJobsAndListsPendingJobs() {
        AtomicLong downloadingId = new AtomicLong();
        AtomicLong processingId = new AtomicLong();

        QuarkusTransaction.requiringNew().run(() -> {
            MusicDownloadJob queued = createJob(
                    MusicDownloadJob.Status.QUEUED
            );
            queued.persist();

            MusicDownloadJob downloading = createJob(
                    MusicDownloadJob.Status.DOWNLOADING
            );
            downloading.startedAt = LocalDateTime.now();
            downloading.persist();
            downloadingId.set(downloading.id);

            MusicDownloadJob processing = createJob(
                    MusicDownloadJob.Status.PROCESSING
            );
            processing.startedAt = LocalDateTime.now();
            processing.persist();
            processingId.set(processing.id);

            MusicDownloadJob completed = createJob(
                    MusicDownloadJob.Status.COMPLETED
            );
            completed.completedAt = LocalDateTime.now();
            completed.persist();
        });

        int requeued = downloadService.requeueInterruptedJobs();

        assertEquals(2, requeued);

        List<Long> queuedIds = downloadService.queuedJobIds();

        assertEquals(3, queuedIds.size());

        QuarkusTransaction.requiringNew().run(() -> {
            MusicDownloadJob downloading = MusicDownloadJob.findById(
                    downloadingId.get()
            );
            MusicDownloadJob processing = MusicDownloadJob.findById(
                    processingId.get()
            );

            assertEquals(
                    MusicDownloadJob.Status.QUEUED,
                    downloading.status
            );
            assertNull(downloading.startedAt);
            assertEquals(
                    "Interrupted by server restart; requeued",
                    downloading.errorMessage
            );
            assertEquals(
                    MusicDownloadJob.Status.QUEUED,
                    processing.status
            );
        });
    }

    private MusicDownloadJob createJob(MusicDownloadJob.Status status) {
        MusicDownloadJob job = new MusicDownloadJob();
        job.url = "https://www.youtube.com/watch?v=test" + status.name();
        job.status = status;
        job.createdAt = LocalDateTime.now();
        return job;
    }
}
