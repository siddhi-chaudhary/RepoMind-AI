package com.example.repomindai.repository;

import com.example.repomindai.entity.CodeReview;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface CodeReviewRepository extends JpaRepository<CodeReview, Long> {
    @Query("select r from CodeReview r where r.userId = :userId and (:repositoryId is null or r.repositoryId = :repositoryId) and (:branch is null or r.branch = :branch) order by r.id desc")
    Page<CodeReview> search(@Param("userId") long userId, @Param("repositoryId") Long repositoryId, @Param("branch") String branch, Pageable pageable);
    Optional<CodeReview> findByIdAndUserId(long id, long userId);
    List<CodeReview> findByStatusIn(List<String> statuses);
    List<CodeReview> findTop30ByUserIdAndStatusOrderByIdDesc(long userId, String status);
    long countByUserId(long userId);
}
