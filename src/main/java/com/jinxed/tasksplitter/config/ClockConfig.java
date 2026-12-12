package com.jinxed.tasksplitter.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class ClockConfig {

    /** The machine's own time zone decides what "today" means, since the app is single-user and self-hosted. */
    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
