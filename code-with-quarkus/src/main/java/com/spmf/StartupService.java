package com.spmf;

import io.quarkus.arc.profile.UnlessBuildProfile;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import io.quarkus.runtime.StartupEvent;

@ApplicationScoped
@UnlessBuildProfile("test")
public class StartupService {

    @Inject
    @ConfigProperty(name = "startup.media.scan.enabled", defaultValue = "true")
    boolean scanEnabled;

    void onStart(
            @Observes StartupEvent ev,
            MediaScannerService scanner
    ) {

        if (!scanEnabled) {
            return;
        }

        System.out.println(
                "STARTUP SCAN"
        );

        scanner.scanVideos();
    }
}