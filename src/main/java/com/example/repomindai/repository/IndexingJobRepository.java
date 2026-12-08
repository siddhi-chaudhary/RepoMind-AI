package com.example.repomindai.repository;

import com.example.repomindai.entity.IndexingJob;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface IndexingJobRepository extends JpaRepository<IndexingJob, Long> {
    Optional<IndexingJob> findFirstByRepositoryIdOrderByIdDesc(long repositoryId);
    Optional<IndexingJob> findByIdAndUserId(long id, long userId);
    List<IndexingJob> findByStatusIn(List<String> statuses);
}
