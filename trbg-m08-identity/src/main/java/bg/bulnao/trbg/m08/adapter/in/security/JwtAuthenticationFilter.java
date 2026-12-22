package bg.bulnao.trbg.m08.adapter.in.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** Чете {@code Authorization: Bearer <jwt>}, попълва Spring Security контекста при валиден токен. */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UserDetailsService userDetailsService;

    public JwtAuthenticationFilter(JwtService jwtService, UserDetailsService userDetailsService) {
        this.jwtService = jwtService;
        this.userDetailsService = userDetailsService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring("Bearer ".length());
            try {
                Claims claims = jwtService.parse(token);
                // Партньорски (client-credentials) токен никога не бива да автентикира тук —
                // това е задачата на PartnerJwtAuthenticationFilter. Двата токен типа са
                // подписани със същия ключ, разчитането само на clientId/username namespace
                // non-collision е крехко defense-in-depth (виж код ревюто от 2026-09-05).
                if (JwtService.TOKEN_USE_PARTNER.equals(claims.get("tu", String.class))) {
                    chain.doFilter(request, response);
                    return;
                }
                String username = claims.getSubject();
                if (username != null && SecurityContextHolder.getContext().getAuthentication() == null) {
                    var userDetails = userDetailsService.loadUserByUsername(username);
                    // Токенът живее 8ч; ако акаунтът е деактивиран междувременно, отказваме
                    // веднага вместо да чакаме изтичането. loadUserByUsername вече чете от
                    // базата при всяка заявка, така че isEnabled() е винаги свежо — отделен
                    // кеш на флага не спестява нищо. ponytail: ако per-request четенето стане
                    // проблем, кеширай целия UserDetails за ~30 мин, не само този флаг.
                    // Ролята трябва да е тази, с която е издаден токенът: иначе eAuth сесия отпреди
                    // повишаване на акаунта получава служебни права, без да мине през КЕП (cert-only).
                    boolean sameRole = userDetails.getAuthorities().stream()
                            .anyMatch(a -> a.getAuthority().equals("ROLE_" + claims.get("role", String.class)));
                    if (userDetails.isEnabled() && sameRole) {
                        var authentication = new UsernamePasswordAuthenticationToken(
                                userDetails, null, userDetails.getAuthorities());
                        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                        SecurityContextHolder.getContext().setAuthentication(authentication);
                    } else {
                        SecurityContextHolder.clearContext();
                    }
                }
            } catch (JwtException | UsernameNotFoundException e) {
                // Невалиден/изтекъл токен или изтрит потребител — оставяме заявката неавтентикирана,
                // SecurityFilterChain-ът отговаря със 401/403 според защитения ресурс.
                SecurityContextHolder.clearContext();
            }
        }
        chain.doFilter(request, response);
    }
}
