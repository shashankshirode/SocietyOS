package com.societyos;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableAsync;

import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

@SpringBootApplication
@EnableAsync
public class SocietyOsApplication {
    public static void main(String[] args) {
        SpringApplication.run(SocietyOsApplication.class, args);
    }

    @Bean(name = "documentVerificationExecutor")
    public Executor documentVerificationExecutor() {
        return Executors.newVirtualThreadPerTaskExecutor();
    }
}
