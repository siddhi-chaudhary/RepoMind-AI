package com.example.repomindai.repository;

import com.example.repomindai.entity.CodeChunk;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface CodeChunkRepository extends JpaRepository<CodeChunk, Long> {
    List<CodeChunk> findByRepositoryId(long repositoryId);
    List<CodeChunk> findByFileId(long fileId);
    void deleteByFileId(long fileId);
}
