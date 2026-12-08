package com.example.repomindai.repository;

import com.example.repomindai.entity.RepositoryFile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface RepositoryFileRepository extends JpaRepository<RepositoryFile, Long> {
    /** Listing projection: never loads file contents. */
    interface Summary { Long getId(); String getPath(); String getLanguage(); long getSizeBytes(); int getLineCount(); String getBlobSha(); }
    List<Summary> findByRepositoryIdOrderByPath(long repositoryId);
    Optional<RepositoryFile> findByIdAndRepositoryId(long id, long repositoryId);
    Optional<RepositoryFile> findByRepositoryIdAndPathHash(long repositoryId, String pathHash);

    @Query("select f.language, count(f) from RepositoryFile f, CodeRepository r where f.repositoryId = r.id and r.userId = :userId group by f.language")
    List<Object[]> languageCounts(@Param("userId") long userId);
}
