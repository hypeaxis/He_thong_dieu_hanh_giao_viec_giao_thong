package com.paul.work_order_backend.security;

import com.paul.work_order_backend.entity.AppUser;
import com.paul.work_order_backend.repository.AppUserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final AppUserRepository userRepository;
    private final HandlerExceptionResolver exceptionResolver;

    public JwtAuthenticationFilter(
            JwtService jwtService,
            AppUserRepository userRepository,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver
    ) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.exceptionResolver = exceptionResolver;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7).trim();
            Optional<JwtService.ParsedToken> parsedOpt = jwtService.parseAndVerify(token);
            if (parsedOpt.isPresent()) {
                JwtService.ParsedToken parsed = parsedOpt.get();
                Optional<AppUser> userOpt;
                try {
                    userOpt = userRepository.findActiveById(parsed.userId());
                } catch (RuntimeException ex) {
                    // Left to the container, a database failure would come back as 401 and end the client's session
                    exceptionResolver.resolveException(request, response, null, ex);
                    return;
                }
                if (userOpt.isPresent()) {
                    AppUser user = userOpt.get();
                    if (user.getRole() == parsed.role()) {
                        ActorPrincipal principal = new ActorPrincipal(
                                user.getId(),
                                user.getUsername(),
                                user.getFullName(),
                                user.getRole()
                        );
                        var auth = new UsernamePasswordAuthenticationToken(
                                principal,
                                null,
                                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))
                        );
                        SecurityContextHolder.getContext().setAuthentication(auth);
                    }
                }
            }
        }
        filterChain.doFilter(request, response);
    }
}
