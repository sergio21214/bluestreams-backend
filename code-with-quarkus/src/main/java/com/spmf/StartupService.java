package com.spmf;

import io.quarkus.arc.profile.UnlessBuildProfile;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;

import io.quarkus.runtime.StartupEvent;

@ApplicationScoped
@UnlessBuildProfile("test")
public class StartupService {

    void onStart(
            @Observes StartupEvent ev,
            MediaScannerService scanner
    ) {

        System.out.println(
                "STARTUP SCAN"
        );

        scanner.scanVideos();
    }
}