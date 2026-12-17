package br.edu.uniamerica.parceiro_auto.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import br.edu.uniamerica.parceiro_auto.repository.UserRepository;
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
    private final UserRepository userRepository;

    public JwtAuthenticationFilter(JwtService jwtService, UserRepository userRepository) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);

        if (header != null && header.startsWith(BEARER_PREFIX)) {
            String token = header.substring(BEARER_PREFIX.length());
            // O "principal" da autenticacao e o id do usuario; os services leem esse id no SecurityContext.
            // Alem da assinatura, a versao da sessao precisa ser a atual da conta (e a conta precisa existir).
            jwtService.extractSession(token)
                    .filter(session -> userRepository.findSessionVersionById(session.userId())
                            .map(current -> current == session.version()).orElse(false))
                    .ifPresent(session -> SecurityContextHolder.getContext().setAuthentication(
                            UsernamePasswordAuthenticationToken.authenticated(session.userId(), null, List.of())));
        }

        // Sem token ou com token invalido a requisicao segue anonima.
        // Se a rota for protegida, o Spring Security responde 401 pelo SecurityErrorHandler.
        chain.doFilter(request, response);
    }
}
