package com.example.repomindai.repository;

import com.example.repomindai.entity.ReviewComparison;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ReviewComparisonRepository extends JpaRepository<ReviewComparison, Long> {
}
