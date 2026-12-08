package com.example.repomindai.controller;

import com.example.repomindai.assistant.AssistantService;
import com.example.repomindai.dto.Dtos;
import com.example.repomindai.security.AppUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/conversations")
public class AssistantController {
    private final AssistantService assistant;

    public AssistantController(AssistantService assistant) {
        this.assistant = assistant;
    }

    @GetMapping
    List<Dtos.ConversationView> list(@AuthenticationPrincipal AppUser user, @RequestParam long repositoryId) {
        return assistant.list(user.id(), repositoryId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Dtos.ConversationView create(@AuthenticationPrincipal AppUser user, @Valid @RequestBody Dtos.NewConversation body) {
        return assistant.create(user.id(), body);
    }

    @GetMapping("/{id}/messages")
    List<Dtos.ChatMessage> messages(@AuthenticationPrincipal AppUser user, @PathVariable long id) {
        return assistant.messages(user.id(), id);
    }

    @PostMapping("/{id}/messages")
    Dtos.ChatMessage ask(@AuthenticationPrincipal AppUser user, @PathVariable long id, @Valid @RequestBody Dtos.Ask body) {
        return assistant.ask(user.id(), id, body);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal AppUser user, @PathVariable long id) {
        assistant.delete(user.id(), id);
    }
}
