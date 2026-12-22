package com.project_x.notification.email;

import com.project_x.core.security.AccessTokenValidator;
import com.project_x.core.websocket.StompAuthChannelInterceptor;
import com.project_x.core.websocket.WebSocketConfig;
import com.project_x.core.websocket.WebSocketSessionRegistry;
import com.project_x.notification.model.SendEmail;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

/**
 * Checks that @Async on AsyncEmailService really runs on the email pool, with
 * the WebSocket executors present as they are in the app.
 */
@SpringBootTest(classes = AsyncEmailServiceIntegrationTests.TestApplication.class)
class AsyncEmailServiceIntegrationTests {

    @MockitoBean
    EmailService emailService;

    @MockitoBean
    AccessTokenValidator accessTokenValidator;

    @Autowired
    AsyncEmailService asyncEmailService;

    @Test
    void sendRunsOnTheEmailPool() throws Exception {
        CompletableFuture<String> sendingThread = new CompletableFuture<>();
        doAnswer(invocation -> {
            sendingThread.complete(Thread.currentThread().getName());
            return null;
        }).when(emailService).sendEmailWithParamMap(any());

        SendEmail email = new SendEmail();
        email.setRecipientsEmails(List.of("ada@example.com"));
        asyncEmailService.send(email);

        assertThat(sendingThread.get(5, TimeUnit.SECONDS))
                .startsWith("email-")
                .isNotEqualTo(Thread.currentThread().getName());
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAsync
    @Import({
            AsyncEmailService.class,
            EmailAsyncConfig.class,
            WebSocketConfig.class,
            StompAuthChannelInterceptor.class,
            WebSocketSessionRegistry.class
    })
    static class TestApplication {
    }
}
