package com.example.repomindai;

import com.example.repomindai.config.AppProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(AppProperties.class)
public class RepoMindApplication {
    public static void main(String[] args) {
        SpringApplication.run(RepoMindApplication.class, args);
    }
}
