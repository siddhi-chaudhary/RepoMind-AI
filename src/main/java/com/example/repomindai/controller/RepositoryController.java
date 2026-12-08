package com.example.repomindai.controller;

import com.example.repomindai.dto.Dtos;
import com.example.repomindai.indexing.IndexingService;
import com.example.repomindai.retrieval.RetrievalService;
import com.example.repomindai.security.AppUser;
import com.example.repomindai.service.RepositoryService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
public class RepositoryController {
    private final RepositoryService repositories;
    private final IndexingService indexing;
    private final RetrievalService retrieval;

    public RepositoryController(RepositoryService repositories, IndexingService indexing, RetrievalService retrieval) {
        this.repositories = repositories;
        this.indexing = indexing;
        this.retrieval = retrieval;
    }

    @GetMapping("/repositories")
    List<Dtos.Repo> list(@AuthenticationPrincipal AppUser user) {
        return repositories.list(user.id());
    }

    @PostMapping("/repositories")
    @ResponseStatus(HttpStatus.CREATED)
    Dtos.Repo add(@AuthenticationPrincipal AppUser user, @Valid @RequestBody Dtos.ImportRepository body) {
        return repositories.add(user.id(), body);
    }

    @GetMapping("/repositories/{id}")
    Dtos.Repo get(@AuthenticationPrincipal AppUser user, @PathVariable long id) {
        return repositories.get(user.id(), id);
    }

    @DeleteMapping("/repositories/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal AppUser user, @PathVariable long id) {
        repositories.delete(user.id(), id);
    }

    @PostMapping("/repositories/{id}/refresh")
    Dtos.Repo refresh(@AuthenticationPrincipal AppUser user, @PathVariable long id) {
        return repositories.refresh(user.id(), id);
    }

    @PutMapping("/repositories/{id}/branch")
    Dtos.Repo branch(@AuthenticationPrincipal AppUser user, @PathVariable long id, @Valid @RequestBody Dtos.SelectBranch body) {
        return repositories.selectBranch(user.id(), id, body.branch());
    }

    @GetMapping("/repositories/{id}/branches")
    List<Dtos.Branch> branches(@AuthenticationPrincipal AppUser user, @PathVariable long id) {
        return repositories.branchList(user.id(), id);
    }

    @GetMapping("/repositories/{id}/revisions")
    List<Dtos.Revision> revisions(@AuthenticationPrincipal AppUser user, @PathVariable long id) {
        return repositories.revisionList(user.id(), id);
    }

    @GetMapping("/repositories/{id}/files")
    List<Dtos.FileNode> files(@AuthenticationPrincipal AppUser user, @PathVariable long id) {
        return repositories.fileList(user.id(), id);
    }

    @GetMapping("/repositories/{id}/files/{fileId}")
    Dtos.FileContent file(@AuthenticationPrincipal AppUser user, @PathVariable long id, @PathVariable long fileId) {
        return repositories.file(user.id(), id, fileId);
    }

    @PostMapping("/repositories/{id}/index")
    @ResponseStatus(HttpStatus.ACCEPTED)
    Dtos.Job index(@AuthenticationPrincipal AppUser user, @PathVariable long id) {
        return indexing.start(user.id(), id);
    }

    @PostMapping("/jobs/{jobId}/cancel")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void cancel(@AuthenticationPrincipal AppUser user, @PathVariable long jobId) {
        indexing.cancel(user.id(), jobId);
    }

    @PostMapping("/search")
    Dtos.SearchResponse search(@AuthenticationPrincipal AppUser user, @Valid @RequestBody Dtos.SearchRequest body) {
        return retrieval.search(user.id(), body);
    }
}
