package bg.bulnao.trbg.m08.adapter.in.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Валидира партньорски (client-credentials) Bearer токен за {@code /api/v1/partner/**}.
 * Отделен от {@link JwtAuthenticationFilter} — партньорският принципал е
 * {@link PartnerPrincipal} (орган по чл. 5), не потребител, и не се прави
 * {@code loadUserByUsername}.
 */
@Component
public class PartnerJwtAuthenticationFilter extends OncePerRequestFilter {

    private static final SimpleGrantedAuthority ROLE_PARTNER = new SimpleGrantedAuthority("ROLE_PARTNER");

    private final JwtService jwtService;

    public PartnerJwtAuthenticationFilter(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")
                && SecurityContextHolder.getContext().getAuthentication() == null) {
            try {
                Claims claims = jwtService.parse(header.substring("Bearer ".length()));
                if (JwtService.TOKEN_USE_PARTNER.equals(claims.get("tu", String.class))) {
                    String clientId = claims.getSubject();
                    String authorityBodyCode = claims.get("abc", String.class);
                    if (clientId != null && authorityBodyCode != null) {
                        var principal = new PartnerPrincipal(clientId, authorityBodyCode);
                        var authentication = new UsernamePasswordAuthenticationToken(
                                principal, null, List.of(ROLE_PARTNER));
                        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                        SecurityContextHolder.getContext().setAuthentication(authentication);
                    }
                }
            } catch (JwtException e) {
                SecurityContextHolder.clearContext();
            }
        }
        chain.doFilter(request, response);
    }
}
