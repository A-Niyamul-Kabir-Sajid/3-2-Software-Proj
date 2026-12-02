package edu.kuet.classsync.chat.config;

import edu.kuet.classsync.auth.jwt.JwtService;
import edu.kuet.classsync.auth.jwt.TokenBlacklistService;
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

@Component
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private final JwtService jwtService;
    private final TokenBlacklistService blacklist;
    private final UserDetailsService userDetailsService;

    public StompAuthChannelInterceptor(JwtService jwtService, TokenBlacklistService blacklist,
                                       UserDetailsService userDetailsService) {
        this.jwtService = jwtService;
        this.blacklist = blacklist;
        this.userDetailsService = userDetailsService;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor =
                MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || !StompCommand.CONNECT.equals(accessor.getCommand())) {
            return message;
        }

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
        return message;
    }
}
