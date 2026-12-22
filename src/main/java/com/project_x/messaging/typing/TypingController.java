package com.project_x.messaging.typing;

import com.project_x.messaging.dto.request.TypingRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Controller;

import java.security.Principal;
import java.util.UUID;

/**
 * Receives STOMP SEND frames at {@code /app/typing}. The STOMP auth
 * interceptor has already checked the session's token, and the principal's
 * name is the user id.
 */
@Controller
@RequiredArgsConstructor
public class TypingController {

    private final TypingService typingService;

    @MessageMapping("/typing")
    public void typing(@Payload TypingRequest request, Principal principal) {
        typingService.relay(UUID.fromString(principal.getName()), request);
    }
}
