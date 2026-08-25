package com.scheduler.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Configuration
@EnableScheduling
@EnableAsync
public class AsyncConfig {

    @Bean(destroyMethod = "shutdown")
    public ExecutorService jobExecutionPool() {
        return Executors.newFixedThreadPool(16);
    }
}
