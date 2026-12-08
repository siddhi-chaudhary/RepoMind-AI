package com.example.repomindai.repository;

import com.example.repomindai.entity.RepositoryBranch;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface RepositoryBranchRepository extends JpaRepository<RepositoryBranch, Long> {
    List<RepositoryBranch> findByRepositoryIdOrderByName(long repositoryId);
    void deleteByRepositoryId(long repositoryId);
}
