package edu.kuet.classsync.chat.config;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import edu.kuet.classsync.auth.jwt.JwtService;
import edu.kuet.classsync.auth.jwt.TokenBlacklistService;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.core.userdetails.UserDetailsService;

@ExtendWith(MockitoExtension.class)
class StompAuthChannelInterceptorTest {

    @Mock JwtService jwtService;
    @Mock TokenBlacklistService blacklist;
    @Mock UserDetailsService userDetailsService;
    private StompAuthChannelInterceptor interceptor;

    @BeforeEach
    void setUp() {
        interceptor = new StompAuthChannelInterceptor(jwtService, blacklist, userDetailsService);
    }

    @Test
    void connect_withoutBearerToken_isRejected() {
        assertThatThrownBy(() -> interceptor.preSend(connectMessage(null), mock(MessageChannel.class)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Missing or invalid Authorization header");

        verifyNoInteractions(jwtService, blacklist, userDetailsService);
    }

    @Test
    void connect_withInvalidToken_isRejected() {
        org.mockito.BDDMockito.given(jwtService.parse("invalid")).willReturn(Optional.empty());

        assertThatThrownBy(() -> interceptor.preSend(
                        connectMessage("Bearer invalid"), mock(MessageChannel.class)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Invalid or expired JWT");

        verifyNoInteractions(blacklist, userDetailsService);
    }

    private static Message<byte[]> connectMessage(String authorization) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        if (authorization != null) {
            accessor.addNativeHeader("Authorization", authorization);
        }
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }
}
