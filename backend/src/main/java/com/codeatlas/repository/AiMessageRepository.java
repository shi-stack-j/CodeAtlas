package com.codeatlas.repository;

import com.codeatlas.entity.AiMessage;
import com.codeatlas.entity.AiMessageStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AiMessageRepository extends JpaRepository<AiMessage, UUID> {

    Page<AiMessage> findByConversationIdOrderByCreatedAtAsc(UUID conversationId, Pageable pageable);

    List<AiMessage> findByConversationIdAndStatusOrderByCreatedAtDesc(
            UUID conversationId,
            AiMessageStatus status,
            Pageable pageable
    );
}
