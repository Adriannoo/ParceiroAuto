package br.edu.uniamerica.parceiro_auto.security;

import br.edu.uniamerica.parceiro_auto.repository.UserRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

// Regras de seguranca da API: quem pode acessar o que, e como.
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, JwtService jwtService,
                                                   UserRepository userRepository,
                                                   SecurityErrorHandler errorHandler) throws Exception {
        return http
                // CORS dentro do Spring Security: assim o preflight e as respostas 401/403 tambem
                // recebem os headers de CORS (senao o navegador bloqueia e o front acha que o servidor caiu).
                .cors(Customizer.withDefaults())
                // CSRF so protege autenticacao por cookie. Com o token no header Authorization nao ha
                // cookie para um site malicioso aproveitar; ligado, ele bloquearia todo POST/PUT/DELETE com 403.
                .csrf(AbstractHttpConfigurer::disable)
                // STATELESS: o servidor nao guarda sessao. Cada requisicao se prova sozinha com o token.
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // Preflight do CORS (o navegador manda sem token).
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        // Cadastro, confirmacao do e-mail e login: e aqui que o usuario recebe o token.
                        .requestMatchers(HttpMethod.POST, "/api/users", "/api/users/login",
                                "/api/users/verify-email", "/api/users/verify-email/resend",
                                "/api/users/password-reset", "/api/users/password-reset/confirm",
                                "/api/users/login-code", "/api/users/login-code/confirm").permitAll()
                        // Documentacao da API e a pagina de erro padrao do Spring.
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html", "/error").permitAll()
                        // Todo o resto exige token valido.
                        .anyRequest().authenticated())
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(errorHandler)   // 401
                        .accessDeniedHandler(errorHandler))       // 403
                // Valida o JWT antes do filtro padrao de login do Spring.
                .addFilterBefore(new JwtAuthenticationFilter(jwtService, userRepository), UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    // Origens vem do application.properties (app.cors.allowed-origins), sem endereco fixo no codigo.
    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${app.cors.allowed-origins}") List<String> allowedOrigins) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(allowedOrigins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"));
        config.setAllowedHeaders(List.of("Content-Type", "Authorization"));
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
