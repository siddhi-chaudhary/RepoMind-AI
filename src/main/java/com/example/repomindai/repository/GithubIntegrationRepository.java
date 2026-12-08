package com.example.repomindai.repository;

import com.example.repomindai.entity.GithubIntegration;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface GithubIntegrationRepository extends JpaRepository<GithubIntegration, Long> {
    Optional<GithubIntegration> findByUserId(long userId);
}
