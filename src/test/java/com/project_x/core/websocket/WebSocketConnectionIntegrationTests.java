package com.project_x.core.websocket;

import com.project_x.core.exception.InvalidCredentialException;
import com.project_x.core.security.AccessTokenValidator;
import com.project_x.core.security.AccessTokenValidator.ValidatedAccessToken;
import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.user.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.tomcat.autoconfigure.servlet.TomcatServletWebServerAutoConfiguration;
import org.springframework.boot.webmvc.autoconfigure.DispatcherServletAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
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

    @Autowired
    SimpMessagingTemplate messagingTemplate;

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
    void connectionWithRejectedTokenFails() {
        when(accessTokenValidator.validate("refresh-token")).thenThrow(new InvalidCredentialException("Token is not an access token"));

        assertThatThrownBy(() -> connect("refresh-token").get(5, TimeUnit.SECONDS))
                .isInstanceOf(ExecutionException.class);
    }

    private CompletableFuture<StompSession> connect(String token) {
        WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());
        client.setMessageConverter(new StringMessageConverter());
        StompHeaders connectHeaders = new StompHeaders();
        connectHeaders.add("Authorization", "Bearer " + token);
        return client.connectAsync("ws://localhost:" + port + "/ws", new WebSocketHttpHeaders(), connectHeaders,
                new StompSessionHandlerAdapter() {
                });
    }

    @Configuration(proxyBeanMethods = false)
    @ImportAutoConfiguration({
            TomcatServletWebServerAutoConfiguration.class,
            DispatcherServletAutoConfiguration.class
    })
    @Import({WebSocketConfig.class, StompAuthChannelInterceptor.class, WebSocketSessionRegistry.class})
    static class TestApplication {
    }
}
