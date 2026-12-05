package edu.kuet.classsync.chat.config;

import edu.kuet.classsync.auth.jwt.JwtService;
import edu.kuet.classsync.auth.jwt.TokenBlacklistService;
import edu.kuet.classsync.classroom.ClassroomMemberRepository;
import java.security.Principal;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Component;

/** Authenticates STOMP CONNECT via JWT and enforces approved classroom membership on SUBSCRIBE and SEND. */
@Component
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private static final Pattern ROOM_TOPIC = Pattern.compile(
            "^/topic/classrooms/(\\d+)/(chat|presence|notifications)$");
    private static final Pattern ROOM_SEND = Pattern.compile(
            "^/app/classrooms/(\\d+)/chat\\.send$");
    private static final Pattern LEGACY_DEST = Pattern.compile(
            "^(/topic/(class|presence|notifications)|/app/chat\\.send)$");

    private final JwtService jwtService;
    private final TokenBlacklistService blacklist;
    private final UserDetailsService userDetailsService;
    private final ClassroomMemberRepository memberRepository;

    public StompAuthChannelInterceptor(
            JwtService jwtService,
            TokenBlacklistService blacklist,
            UserDetailsService userDetailsService,
            ClassroomMemberRepository memberRepository) {
        this.jwtService = jwtService;
        this.blacklist = blacklist;
        this.userDetailsService = userDetailsService;
        this.memberRepository = memberRepository;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }

        if (StompCommand.CONNECT.equals(accessor.getCommand())) {
            StompHeaderAccessor mutable = accessor.isMutable() ? accessor : StompHeaderAccessor.wrap(message);
            authenticateConnect(mutable);
            return org.springframework.messaging.support.MessageBuilder.createMessage(
                    message.getPayload(), mutable.getMessageHeaders());
        }

        if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())
                || StompCommand.SEND.equals(accessor.getCommand())) {
            authorizeDestination(accessor);
        }
        return message;
    }

    private void authenticateConnect(StompHeaderAccessor accessor) {
        String authorization = accessor.getFirstNativeHeader("Authorization");
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw new IllegalArgumentException("Missing or invalid Authorization header");
        }

        String token = authorization.substring("Bearer ".length());
        var claims = jwtService.parse(token)
                .filter(candidate -> !blacklist.isRevoked(candidate.getId()))
                .orElseThrow(() -> new IllegalArgumentException("Invalid or expired JWT"));

        try {
            UserDetails user = userDetailsService.loadUserByUsername(claims.getSubject());
            if (!user.isEnabled()) {
                throw new IllegalArgumentException("Account is disabled");
            }
            var authentication =
                    new UsernamePasswordAuthenticationToken(user.getUsername(), null, user.getAuthorities());
            accessor.setUser(authentication);
            accessor.setLeaveMutable(true);
        } catch (UsernameNotFoundException ex) {
            throw new IllegalArgumentException("User no longer exists");
        }
    }

    private void authorizeDestination(StompHeaderAccessor accessor) {
        Principal principal = accessor.getUser();
        if (principal == null || principal.getName() == null) {
            throw new IllegalArgumentException("Authentication required");
        }
        String destination = accessor.getDestination();
        if (destination == null || destination.isBlank()) {
            throw new IllegalArgumentException("Missing STOMP destination");
        }
        if ("/user/queue/notifications".equals(destination)) {
            return;
        }

        Matcher roomPattern = StompCommand.SUBSCRIBE.equals(accessor.getCommand())
                ? ROOM_TOPIC.matcher(destination)
                : ROOM_SEND.matcher(destination);
        if (roomPattern.matches()) {
            Long roomId = Long.valueOf(roomPattern.group(1));
            boolean approved = memberRepository
                    .findByRoomIdAndUserEmailAndApprovedTrue(roomId, principal.getName())
                    .isPresent();
            if (!approved) {
                throw new IllegalArgumentException("Not an approved member of classroom " + roomId);
            }
            return;
        }

        if (LEGACY_DEST.matcher(destination).matches()) {
            boolean legacyMember = memberRepository
                    .findByRoomLegacyMarkerAndUserEmailAndApprovedTrue("original", principal.getName())
                    .isPresent();
            if (!legacyMember) {
                throw new IllegalArgumentException("Legacy classroom membership required for " + destination);
            }
            return;
        }

        throw new IllegalArgumentException("Unsupported STOMP destination: " + destination);
    }
}
