package edu.kuet.classsync.chat.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import edu.kuet.classsync.auth.jwt.JwtService;
import edu.kuet.classsync.auth.jwt.TokenBlacklistService;
import edu.kuet.classsync.classroom.ClassroomMember;
import edu.kuet.classsync.classroom.ClassroomMemberRepository;
import io.jsonwebtoken.Claims;
import java.util.List;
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
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;

@ExtendWith(MockitoExtension.class)
class StompAuthChannelInterceptorTest {

    @Mock JwtService jwtService;
    @Mock TokenBlacklistService blacklist;
    @Mock UserDetailsService userDetailsService;
    @Mock ClassroomMemberRepository memberRepository;
    @Mock MessageChannel channel;
    @Mock Claims claims;
    @Mock ClassroomMember approvedMember;

    StompAuthChannelInterceptor interceptor;

    @BeforeEach
    void setUp() {
        interceptor = new StompAuthChannelInterceptor(
                jwtService, blacklist, userDetailsService, memberRepository);
    }

    @Test
    void connect_validJwt_authenticatesPrincipal() {
        given(claims.getId()).willReturn("jti-1");
        given(claims.getSubject()).willReturn("ana@kuet.ac.bd");
        given(jwtService.parse("good-token")).willReturn(Optional.of(claims));
        given(blacklist.isRevoked("jti-1")).willReturn(false);
        UserDetails details = User.withUsername("ana@kuet.ac.bd").password("x").roles("STUDENT").build();
        given(userDetailsService.loadUserByUsername("ana@kuet.ac.bd")).willReturn(details);

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setNativeHeader("Authorization", "Bearer good-token");
        Message<?> msg = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        Message<?> out = interceptor.preSend(msg, channel);
        StompHeaderAccessor result = StompHeaderAccessor.wrap(out);
        assertThat(result.getUser()).isNotNull();
        assertThat(result.getUser().getName()).isEqualTo("ana@kuet.ac.bd");
    }

    @Test
    void connect_missingOrRevokedToken_throws() {
        StompHeaderAccessor missing = StompHeaderAccessor.create(StompCommand.CONNECT);
        assertThatThrownBy(() -> interceptor.preSend(
                MessageBuilder.createMessage(new byte[0], missing.getMessageHeaders()), channel))
                .isInstanceOf(IllegalArgumentException.class);

        given(claims.getId()).willReturn("jti-revoked");
        given(jwtService.parse("revoked")).willReturn(Optional.of(claims));
        given(blacklist.isRevoked("jti-revoked")).willReturn(true);
        StompHeaderAccessor rev = StompHeaderAccessor.create(StompCommand.CONNECT);
        rev.setNativeHeader("Authorization", "Bearer revoked");
        assertThatThrownBy(() -> interceptor.preSend(
                MessageBuilder.createMessage(new byte[0], rev.getMessageHeaders()), channel))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void subscribeAndSend_approvedMember_succeeds() {
        given(memberRepository.findByRoomIdAndUserEmailAndApprovedTrue(7L, "ana@kuet.ac.bd"))
                .willReturn(Optional.of(approvedMember));

        StompHeaderAccessor sub = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        sub.setUser(new UsernamePasswordAuthenticationToken("ana@kuet.ac.bd", null, List.of()));
        sub.setDestination("/topic/classrooms/7/chat");
        assertThat(interceptor.preSend(MessageBuilder.createMessage(new byte[0], sub.getMessageHeaders()), channel))
                .isNotNull();

        StompHeaderAccessor send = StompHeaderAccessor.create(StompCommand.SEND);
        send.setUser(new UsernamePasswordAuthenticationToken("ana@kuet.ac.bd", null, List.of()));
        send.setDestination("/app/classrooms/7/chat.send");
        assertThat(interceptor.preSend(MessageBuilder.createMessage(new byte[0], send.getMessageHeaders()), channel))
                .isNotNull();
    }

    @Test
    void subscribe_nonMemberOrOtherRoom_rejected() {
        given(memberRepository.findByRoomIdAndUserEmailAndApprovedTrue(99L, "ana@kuet.ac.bd"))
                .willReturn(Optional.empty());

        StompHeaderAccessor sub = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        sub.setUser(new UsernamePasswordAuthenticationToken("ana@kuet.ac.bd", null, List.of()));
        sub.setDestination("/topic/classrooms/99/notifications");
        assertThatThrownBy(() -> interceptor.preSend(
                MessageBuilder.createMessage(new byte[0], sub.getMessageHeaders()), channel))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("99");
    }

    @Test
    void send_nonMember_rejected() {
        given(memberRepository.findByRoomIdAndUserEmailAndApprovedTrue(55L, "outsider@kuet.ac.bd"))
                .willReturn(Optional.empty());

        StompHeaderAccessor send = StompHeaderAccessor.create(StompCommand.SEND);
        send.setUser(new UsernamePasswordAuthenticationToken("outsider@kuet.ac.bd", null, List.of()));
        send.setDestination("/app/classrooms/55/chat.send");
        assertThatThrownBy(() -> interceptor.preSend(
                MessageBuilder.createMessage(new byte[0], send.getMessageHeaders()), channel))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
