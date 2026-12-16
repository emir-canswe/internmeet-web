package com.internmeet.web.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AppConfig {

    /** Son başvuru tarihi gibi zaman kuralları testlerde sabit saatle denenebilsin diye. */
    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
