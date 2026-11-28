package br.edu.uniamerica.parceiro_auto.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

// Roda uma vez em cada requisicao, antes dos controllers.
// Le o header "Authorization: Bearer <token>" e, se o token for valido, marca a requisicao como autenticada.
// Nao e um @Component de proposito: e criado no SecurityConfig para so existir dentro do Spring Security.
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtService jwtService;

    public JwtAuthenticationFilter(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);

        if (header != null && header.startsWith(BEARER_PREFIX)) {
            String token = header.substring(BEARER_PREFIX.length());
            // O "principal" da autenticacao e o id do usuario; os services leem esse id no SecurityContext.
            jwtService.extractUserId(token).ifPresent(userId -> SecurityContextHolder.getContext().setAuthentication(
                    UsernamePasswordAuthenticationToken.authenticated(userId, null, List.of())));
        }

        // Sem token ou com token invalido a requisicao segue anonima.
        // Se a rota for protegida, o Spring Security responde 401 pelo SecurityErrorHandler.
        chain.doFilter(request, response);
    }
}
