package com.project_x.messaging.typing;

import com.project_x.messaging.repository.ConversationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Remembers who is in each conversation, so typing events, which arrive every
 * few seconds while someone types, do not each cost a database query.
 *
 * <p>Safe to keep without expiry: a conversation's participants never change.
 * Unknown ids are remembered too, so random ids cannot be used to hit the
 * database. Bounded, dropping the least recently used entries.</p>
 */
@Component
@RequiredArgsConstructor
public class ConversationParticipantCache {

    static final int MAX_ENTRIES = 10_000;

    private final ConversationRepository conversationRepository;

    private final Map<UUID, Optional<ConversationParticipants>> entries = Collections.synchronizedMap(
            new LinkedHashMap<>(256, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<UUID, Optional<ConversationParticipants>> eldest) {
                    return size() > MAX_ENTRIES;
                }
            });

    public Optional<ConversationParticipants> find(UUID conversationId) {
        Optional<ConversationParticipants> cached = entries.get(conversationId);
        if (cached != null) {
            return cached;
        }
        // Not under the lock: two threads may both query on a first miss, which is harmless.
        Optional<ConversationParticipants> loaded = conversationRepository
                .findParticipants(conversationId)
                .map(row -> new ConversationParticipants(row.getSeekerId(), row.getOwnerId()));
        entries.put(conversationId, loaded);
        return loaded;
    }
}
