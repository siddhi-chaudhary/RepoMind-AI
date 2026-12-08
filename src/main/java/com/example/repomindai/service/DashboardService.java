package com.example.repomindai.service;

import com.example.repomindai.dto.Dtos;
import com.example.repomindai.entity.CodeRepository;
import com.example.repomindai.repository.*;
import com.example.repomindai.review.ReviewService;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class DashboardService {
    private final CodeRepositoryRepository repositories;
    private final RepositoryFileRepository files;
    private final CodeReviewRepository reviews;
    private final ReviewFindingRepository findings;
    private final ConversationRepository conversations;
    private final NotificationRepository notifications;
    private final ReviewService reviewService;

    public DashboardService(CodeRepositoryRepository repositories, RepositoryFileRepository files,
                            CodeReviewRepository reviews, ReviewFindingRepository findings,
                            ConversationRepository conversations, NotificationRepository notifications,
                            ReviewService reviewService) {
        this.repositories = repositories;
        this.files = files;
        this.reviews = reviews;
        this.findings = findings;
        this.conversations = conversations;
        this.notifications = notifications;
        this.reviewService = reviewService;
    }

    public Map<String, Object> summary(long userId) {
        List<CodeRepository> repos = repositories.findByUserIdOrderByCreatedAtDesc(userId);
        Map<String, Long> severity = counts(findings.severityCounts(userId));
        Map<String, Object> cards = new LinkedHashMap<>();
        cards.put("repositories", repos.size());
        cards.put("indexed", repos.stream().filter(r -> r.getIndexStatus().equals("INDEXED")).count());
        cards.put("reviews", reviews.countByUserId(userId));
        cards.put("findings", severity.values().stream().mapToLong(Long::longValue).sum());
        cards.put("critical", severity.getOrDefault("CRITICAL", 0L));
        cards.put("high", severity.getOrDefault("HIGH", 0L));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("cards", cards);
        out.put("severity", severity);
        out.put("categories", counts(findings.categoryCounts(userId)));
        out.put("languages", counts(files.languageCounts(userId)));
        out.put("indexStatus", repos.stream().collect(Collectors.groupingBy(CodeRepository::getIndexStatus, Collectors.counting())));
        out.put("history", reviewService.recentCompleted(userId));
        out.put("recentRepositories", repos.stream().limit(5).map(r -> activity(r, r.getCreatedAt())).toList());
        out.put("recentlyIndexed", repos.stream().filter(r -> r.getLastIndexedAt() != null)
                .sorted(Comparator.comparing(CodeRepository::getLastIndexedAt).reversed()).limit(5)
                .map(r -> activity(r, r.getLastIndexedAt())).toList());
        out.put("latestFindings", reviewService.latestFindings(userId, 5));
        out.put("conversations", conversations.findTop5ByUserIdOrderByIdDesc(userId).stream().map(Dtos.ConversationView::of).toList());
        out.put("notifications", notifications.findTop10ByUserIdOrderByIdDesc(userId).stream()
                .map(n -> Map.of("message", n.getMessage(), "link", n.getLink() == null ? "" : n.getLink(), "at", n.getCreatedAt())).toList());
        return out;
    }

    private static Map<String, Object> activity(CodeRepository r, java.time.Instant at) {
        return Map.of("id", r.getId(), "name", r.getOwner() + "/" + r.getName(), "at", at);
    }

    private static Map<String, Long> counts(List<Object[]> rows) {
        Map<String, Long> out = new LinkedHashMap<>();
        rows.forEach(r -> out.put((String) r[0], (Long) r[1]));
        return out;
    }
}
