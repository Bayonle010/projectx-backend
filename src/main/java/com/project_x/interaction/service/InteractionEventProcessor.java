package com.project_x.interaction.service;

import com.project_x.interaction.dto.InteractionEventMessage;
import com.project_x.interaction.repository.UserPropertyInteractionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class InteractionEventProcessor {

    private final UserPropertyInteractionRepository interactionRepository;

    @Transactional
    public void process(InteractionEventMessage event) {
        interactionRepository.insertIfAbsent(
                event.eventId(),
                event.userId(),
                event.listingId(),
                event.interactionType().name(),
                event.occurredAt()
        );
    }
}
