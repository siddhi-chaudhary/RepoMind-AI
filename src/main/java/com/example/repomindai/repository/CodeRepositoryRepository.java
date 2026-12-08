package com.example.repomindai.repository;

import com.example.repomindai.entity.CodeRepository;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface CodeRepositoryRepository extends JpaRepository<CodeRepository, Long> {
    List<CodeRepository> findByUserIdOrderByCreatedAtDesc(long userId);
    Optional<CodeRepository> findByIdAndUserId(long id, long userId);
    boolean existsByUserIdAndOwnerAndName(long userId, String owner, String name);
    long countByUserId(long userId);
}
