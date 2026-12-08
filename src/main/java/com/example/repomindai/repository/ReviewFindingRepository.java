package com.example.repomindai.repository;

import com.example.repomindai.entity.ReviewFinding;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Pageable;
import java.util.List;
import java.util.Optional;

public interface ReviewFindingRepository extends JpaRepository<ReviewFinding, Long> {
    List<ReviewFinding> findByReviewIdOrderById(long reviewId);

    @Query("select f.severity, count(f) from ReviewFinding f, CodeReview r where f.reviewId = r.id and r.userId = :userId group by f.severity")
    List<Object[]> severityCounts(@Param("userId") long userId);

    @Query("select f.category, count(f) from ReviewFinding f, CodeReview r where f.reviewId = r.id and r.userId = :userId group by f.category")
    List<Object[]> categoryCounts(@Param("userId") long userId);

    @Query("select f from ReviewFinding f, CodeReview r where f.reviewId = r.id and r.userId = :userId order by f.id desc")
    List<ReviewFinding> latest(@Param("userId") long userId, Pageable pageable);
}
