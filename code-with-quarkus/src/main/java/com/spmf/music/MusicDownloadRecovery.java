package com.spmf.music;

import io.quarkus.logging.Log;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;

import java.util.List;

@ApplicationScoped
public class MusicDownloadRecovery {

    @Inject
    MusicDownloadService downloadService;

    void onStart(@Observes StartupEvent event) {
        int requeued = downloadService.requeueInterruptedJobs();

        if (requeued > 0) {
            Log.infof(
                    "Requeued %d interrupted music download jobs",
                    requeued
            );
        }

        List<Long> queued = downloadService.queuedJobIds();

        for (Long jobId : queued) {
            downloadService.submitJob(jobId);
        }

        if (!queued.isEmpty()) {
            Log.infof(
                    "Resumed %d queued music download jobs",
                    queued.size()
            );
        }
    }
}
