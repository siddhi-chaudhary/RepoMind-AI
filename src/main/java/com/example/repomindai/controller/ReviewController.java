package com.example.repomindai.controller;

import com.example.repomindai.dto.Dtos;
import com.example.repomindai.review.ReviewService;
import com.example.repomindai.security.AppUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/reviews")
public class ReviewController {
    private final ReviewService reviews;

    public ReviewController(ReviewService reviews) {
        this.reviews = reviews;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    Dtos.Review start(@AuthenticationPrincipal AppUser user, @Valid @RequestBody Dtos.StartReview body) {
        return reviews.start(user.id(), body);
    }

    @GetMapping
    Dtos.PageView<Dtos.Review> list(@AuthenticationPrincipal AppUser user, @RequestParam(required = false) Long repositoryId,
                                    @RequestParam(required = false) String branch, @RequestParam(defaultValue = "0") int page) {
        return reviews.list(user.id(), repositoryId, branch, page);
    }

    @GetMapping("/compare")
    Dtos.Comparison compare(@AuthenticationPrincipal AppUser user, @RequestParam long base, @RequestParam long head) {
        return reviews.compare(user.id(), base, head);
    }

    @GetMapping("/{id}")
    Dtos.ReviewDetail detail(@AuthenticationPrincipal AppUser user, @PathVariable long id) {
        return reviews.detail(user.id(), id);
    }

    @PostMapping("/{id}/cancel")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void cancel(@AuthenticationPrincipal AppUser user, @PathVariable long id) {
        reviews.cancel(user.id(), id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal AppUser user, @PathVariable long id) {
        reviews.delete(user.id(), id);
    }
}
