package com.example.repomindai.repository;

import com.example.repomindai.entity.Conversation;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ConversationRepository extends JpaRepository<Conversation, Long> {
    List<Conversation> findByUserIdAndRepositoryIdOrderByIdDesc(long userId, long repositoryId);
    List<Conversation> findTop5ByUserIdOrderByIdDesc(long userId);
    Optional<Conversation> findByIdAndUserId(long id, long userId);
}
