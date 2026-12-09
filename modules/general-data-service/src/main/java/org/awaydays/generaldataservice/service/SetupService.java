package org.awaydays.generaldataservice.service;

import feign.FeignException;

import io.micrometer.tracing.Tracer;

import jakarta.annotation.PostConstruct;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.boot.ApplicationArguments;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.List;

@Service
@Lazy
@RequiredArgsConstructor
@Slf4j
public class SetupService {
    private final ApplicationArguments applicationArguments;
    private final List<SetupStep> setupSteps;
    private final Tracer tracer;

    @PostConstruct
    void run() throws IOException {
        var selected = selectedSteps();
        var span = tracer.nextSpan().name("application-setup").start();
        try (var scope = tracer.withSpan(span)) {
            for (SetupStep step : selected) {
                log.info("Starting setup step {}", step.name());
                try {
                    step.execute();
                } catch (FeignException failure) {
                    throw new IllegalStateException(
                            "Setup step " + step.name() + " failed with HTTP " + failure.status());
                }
                log.info("Finished setup step {}", step.name());
            }
        } finally {
            span.end();
        }
    }

    private List<SetupStep> selectedSteps() {
        var phases = applicationArguments.getNonOptionArgs();
        if (phases.isEmpty()) return setupSteps;
        if (phases.size() == 1) {
            for (SetupStep step : setupSteps) {
                if (step.name().equals(phases.getFirst())) return List.of(step);
            }
        }
        throw new IllegalArgumentException("Expected no phase, clients, or administrator");
    }
}
