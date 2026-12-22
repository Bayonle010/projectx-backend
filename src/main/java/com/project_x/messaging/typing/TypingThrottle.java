package com.project_x.messaging.typing;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Decides which typing events are worth forwarding. A "started typing" goes
 * through at most once per {@link #START_INTERVAL} for each user and
 * conversation, however often a client sends it. A "stopped typing" goes
 * through only if a start was forwarded and not yet stopped.
 *
 * <p>In memory only; no database.</p>
 */
@Component
public class TypingThrottle {

    static final Duration START_INTERVAL = Duration.ofSeconds(3);
    /** A start this old has long since timed out on the receiver, so its entry can go. */
    static final Duration STALE_AFTER = Duration.ofMinutes(1);

    private final Clock clock;
    private final Map<Key, Instant> lastForwardedStart = new ConcurrentHashMap<>();

    @Autowired
    public TypingThrottle() {
        this(Clock.systemUTC());
    }

    TypingThrottle(Clock clock) {
        this.clock = clock;
    }

    /** Returns true when this event should be sent to the other participant. */
    public boolean shouldForward(UUID userId, UUID conversationId, boolean typing) {
        Key key = new Key(userId, conversationId);
        if (!typing) {
            return lastForwardedStart.remove(key) != null;
        }

        Instant now = clock.instant();
        boolean[] forward = {false};
        lastForwardedStart.compute(key, (ignored, last) -> {
            if (last == null || !now.isBefore(last.plus(START_INTERVAL))) {
                forward[0] = true;
                return now;
            }
            return last;
        });
        return forward[0];
    }

    /** Forgets starts that were never followed by a stop, such as a closed tab. */
    @Scheduled(fixedDelay = 60_000)
    void removeStaleEntries() {
        Instant cutoff = clock.instant().minus(STALE_AFTER);
        lastForwardedStart.values().removeIf(started -> started.isBefore(cutoff));
    }

    int size() {
        return lastForwardedStart.size();
    }

    private record Key(UUID userId, UUID conversationId) {
    }
}
