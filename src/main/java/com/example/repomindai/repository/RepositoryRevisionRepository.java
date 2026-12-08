package com.example.repomindai.repository;

import com.example.repomindai.entity.RepositoryRevision;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface RepositoryRevisionRepository extends JpaRepository<RepositoryRevision, Long> {
    List<RepositoryRevision> findTop20ByRepositoryIdOrderByCreatedAtDesc(long repositoryId);
}
