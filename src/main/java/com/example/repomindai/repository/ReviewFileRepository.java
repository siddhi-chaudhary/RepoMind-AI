package com.example.repomindai.repository;

import com.example.repomindai.entity.ReviewFile;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ReviewFileRepository extends JpaRepository<ReviewFile, Long> {
    List<ReviewFile> findByReviewId(long reviewId);
}
