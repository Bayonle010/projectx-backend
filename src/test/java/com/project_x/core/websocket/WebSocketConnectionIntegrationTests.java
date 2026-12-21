package com.project_x.core.websocket;

import com.project_x.core.exception.InvalidCredentialException;
import com.project_x.core.security.AccessTokenValidator;
import com.project_x.core.security.AccessTokenValidator.ValidatedAccessToken;
import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.messaging.dto.event.ReceiptEvent;
import com.project_x.messaging.enums.MessageStatus;
import com.project_x.messaging.event.MessagingDestinations;
import com.project_x.messaging.event.MessagingPush;
import com.project_x.messaging.event.MessagingPushEvent;
import com.project_x.messaging.event.MessagingPushListener;
import com.project_x.messaging.projection.ConversationParticipantsProjection;
import com.project_x.messaging.repository.ConversationRepository;
import com.project_x.messaging.typing.ConversationParticipantCache;
import com.project_x.messaging.typing.TypingController;
import com.project_x.messaging.typing.TypingService;
import com.project_x.messaging.typing.TypingThrottle;
import com.project_x.user.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.tomcat.autoconfigure.servlet.TomcatServletWebServerAutoConfiguration;
import org.springframework.boot.webmvc.autoconfigure.DispatcherServletAutoConfiguration;
import org.springframework.boot.websocket.autoconfigure.servlet.WebSocketMessagingAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.messaging.MessageHeaders;
import org.springframework.messaging.converter.StringMessageConverter;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import java.lang.reflect.Type;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/** Opens real STOMP connections against the /ws endpoint on a random port. */
@SpringBootTest(
        classes = WebSocketConnectionIntegrationTests.TestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT
)
class WebSocketConnectionIntegrationTests {

    @LocalServerPort
    int port;

    @MockitoBean
    AccessTokenValidator accessTokenValidator;

    @MockitoBean
    ConversationRepository conversationRepository;

    @Autowired
    SimpMessagingTemplate messagingTemplate;

    @Autowired
    MessagingPushListener pushListener;

    @Test
    void userReceivesMessagesSentToTheirOwnQueue() throws Exception {
        UUID userId = UUID.randomUUID();
        when(accessTokenValidator.validate("good-token")).thenReturn(new ValidatedAccessToken(
                User.builder().id(userId).build(),
                AuthenticationIdentity.builder().id(userId.toString()).build(),
                Instant.now().plusSeconds(3600)));

        StompSession session = connect("good-token").get(5, TimeUnit.SECONDS);
        BlockingQueue<String> received = new LinkedBlockingQueue<>();
        session.subscribe("/user/queue/messages", new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return String.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                received.add((String) payload);
            }
        });
        Thread.sleep(300); // let the subscription register

        messagingTemplate.convertAndSendToUser(userId.toString(), "/queue/messages", "hello");
        messagingTemplate.convertAndSendToUser(UUID.randomUUID().toString(), "/queue/messages", "not for you");

        assertThat(received.poll(5, TimeUnit.SECONDS)).isEqualTo("hello");
        assertThat(received.poll(500, TimeUnit.MILLISECONDS)).isNull();
        session.disconnect();
    }

    @Test
    void messagingPushArrivesAsJsonWithIsoTimestamps() throws Exception {
        UUID userId = UUID.randomUUID();
        when(accessTokenValidator.validate("sender-token")).thenReturn(new ValidatedAccessToken(
                User.builder().id(userId).build(),
                AuthenticationIdentity.builder().id(userId.toString()).build(),
                Instant.now().plusSeconds(3600)));

        StompSession session = connect("sender-token").get(5, TimeUnit.SECONDS);
        BlockingQueue<String> received = subscribe(session, "/user/queue/receipts");

        UUID conversationId = UUID.randomUUID();
        UUID upToMessageId = UUID.randomUUID();
        pushListener.onPush(new MessagingPushEvent(List.of(new MessagingPush(
                userId,
                MessagingDestinations.RECEIPTS,
                new ReceiptEvent(conversationId, upToMessageId, MessageStatus.READ, Instant.parse("2026-12-21T09:05:00.123456Z"))
        ))));

        String json = received.poll(5, TimeUnit.SECONDS);
        assertThat(json)
                .contains("\"conversationId\":\"" + conversationId + "\"")
                .contains("\"upToMessageId\":\"" + upToMessageId + "\"")
                .contains("\"status\":\"READ\"")
                .contains("\"at\":\"2026-12-21T09:05:00.123456Z\"");
        session.disconnect();
    }

    @Test
    void typingIsRelayedToTheOtherParticipant() throws Exception {
        UUID seekerId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID conversationId = UUID.randomUUID();
        stubToken("seeker-token", seekerId);
        stubToken("owner-token", ownerId);
        when(conversationRepository.findParticipants(conversationId))
                .thenReturn(Optional.of(participantsRow(seekerId, ownerId)));

        StompSession owner = connect("owner-token").get(5, TimeUnit.SECONDS);
        BlockingQueue<String> ownerReceived = subscribe(owner, "/user/queue/typing");
        StompSession seeker = connect("seeker-token").get(5, TimeUnit.SECONDS);

        StompHeaders headers = new StompHeaders();
        headers.setDestination("/app/typing");
        headers.setContentType(org.springframework.util.MimeTypeUtils.APPLICATION_JSON);
        seeker.send(headers, "{\"conversationId\":\"" + conversationId + "\",\"typing\":true}");

        assertThat(ownerReceived.poll(5, TimeUnit.SECONDS))
                .contains("\"conversationId\":\"" + conversationId + "\"")
                .contains("\"userId\":\"" + seekerId + "\"")
                .contains("\"typing\":true");

        // A second start within the throttle window is dropped.
        seeker.send(headers, "{\"conversationId\":\"" + conversationId + "\",\"typing\":true}");
        assertThat(ownerReceived.poll(500, TimeUnit.MILLISECONDS)).isNull();

        seeker.send(headers, "{\"conversationId\":\"" + conversationId + "\",\"typing\":false}");
        assertThat(ownerReceived.poll(5, TimeUnit.SECONDS)).contains("\"typing\":false");

        seeker.disconnect();
        owner.disconnect();
    }

    @Test
    void connectionWithRejectedTokenFails() {
        when(accessTokenValidator.validate("refresh-token")).thenThrow(new InvalidCredentialException("Token is not an access token"));

        assertThatThrownBy(() -> connect("refresh-token").get(5, TimeUnit.SECONDS))
                .isInstanceOf(ExecutionException.class);
    }

    private static ConversationParticipantsProjection participantsRow(UUID seekerId, UUID ownerId) {
        return new ConversationParticipantsProjection() {
            @Override
            public UUID getSeekerId() {
                return seekerId;
            }

            @Override
            public UUID getOwnerId() {
                return ownerId;
            }
        };
    }

    private void stubToken(String token, UUID userId) {
        when(accessTokenValidator.validate(token)).thenReturn(new ValidatedAccessToken(
                User.builder().id(userId).build(),
                AuthenticationIdentity.builder().id(userId.toString()).build(),
                Instant.now().plusSeconds(3600)));
    }

    private static BlockingQueue<String> subscribe(StompSession session, String destination) throws InterruptedException {
        BlockingQueue<String> received = new LinkedBlockingQueue<>();
        session.subscribe(destination, new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return String.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                received.add((String) payload);
            }
        });
        Thread.sleep(300); // let the subscription register
        return received;
    }

    private CompletableFuture<StompSession> connect(String token) {
        WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());
        // Reads every frame as text, JSON included, so tests can check the exact wire format.
        client.setMessageConverter(new StringMessageConverter() {
            @Override
            protected boolean supportsMimeType(MessageHeaders headers) {
                return true;
            }
        });
        StompHeaders connectHeaders = new StompHeaders();
        connectHeaders.add("Authorization", "Bearer " + token);
        return client.connectAsync("ws://localhost:" + port + "/ws", new WebSocketHttpHeaders(), connectHeaders,
                new StompSessionHandlerAdapter() {
                });
    }

    @Configuration(proxyBeanMethods = false)
    @ImportAutoConfiguration({
            TomcatServletWebServerAutoConfiguration.class,
            DispatcherServletAutoConfiguration.class,
            JacksonAutoConfiguration.class,
            WebSocketMessagingAutoConfiguration.class
    })
    @Import({
            WebSocketConfig.class,
            StompAuthChannelInterceptor.class,
            WebSocketSessionRegistry.class,
            MessagingPushListener.class,
            TypingController.class,
            TypingService.class,
            ConversationParticipantCache.class,
            TypingThrottle.class
    })
    static class TestApplication {
    }
}
