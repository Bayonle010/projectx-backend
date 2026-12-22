package com.project_x.messaging.typing;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class TypingThrottleTests {

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-21T12:00:00Z"));
    private final TypingThrottle throttle = new TypingThrottle(clock);
    private final UUID user = UUID.randomUUID();
    private final UUID conversation = UUID.randomUUID();

    @Test
    void forwardsStartAtMostOncePerInterval() {
        assertThat(throttle.shouldForward(user, conversation, true)).isTrue();
        clock.advance(Duration.ofSeconds(1));
        assertThat(throttle.shouldForward(user, conversation, true)).isFalse();
        clock.advance(Duration.ofSeconds(2));
        assertThat(throttle.shouldForward(user, conversation, true)).isTrue();
    }

    @Test
    void forwardsStopOnlyAfterAForwardedStart() {
        assertThat(throttle.shouldForward(user, conversation, false)).isFalse();

        throttle.shouldForward(user, conversation, true);
        assertThat(throttle.shouldForward(user, conversation, false)).isTrue();
        assertThat(throttle.shouldForward(user, conversation, false)).isFalse();
    }

    @Test
    void startRightAfterStopIsForwarded() {
        throttle.shouldForward(user, conversation, true);
        throttle.shouldForward(user, conversation, false);

        assertThat(throttle.shouldForward(user, conversation, true)).isTrue();
    }

    @Test
    void eachConversationIsThrottledSeparately() {
        throttle.shouldForward(user, conversation, true);

        assertThat(throttle.shouldForward(user, UUID.randomUUID(), true)).isTrue();
        assertThat(throttle.shouldForward(UUID.randomUUID(), conversation, true)).isTrue();
    }

    @Test
    void removesStartsThatWereNeverStopped() {
        throttle.shouldForward(user, conversation, true);
        clock.advance(Duration.ofSeconds(30));
        throttle.shouldForward(user, UUID.randomUUID(), true);
        clock.advance(Duration.ofSeconds(40));

        throttle.removeStaleEntries();

        assertThat(throttle.size()).isEqualTo(1);
    }

    private static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }
    }
}
