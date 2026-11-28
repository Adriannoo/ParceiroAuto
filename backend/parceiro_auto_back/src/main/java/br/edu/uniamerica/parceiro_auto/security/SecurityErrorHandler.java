package br.edu.uniamerica.parceiro_auto.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

// Respostas de erro do Spring Security no mesmo formato da API: { "mensagem": "...", "dados": null }.
// Sem isso o Spring devolve 403 com corpo vazio quando falta o token, e o front nao sabe o que mostrar.
@Component
public class SecurityErrorHandler implements AuthenticationEntryPoint, AccessDeniedHandler {

    static final String UNAUTHORIZED_MESSAGE = "Sessao expirada ou token invalido. Entre novamente.";
    static final String FORBIDDEN_MESSAGE = "Voce nao tem permissao para acessar este recurso";

    // 401: token ausente, invalido ou expirado.
    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        write(response, HttpServletResponse.SC_UNAUTHORIZED, UNAUTHORIZED_MESSAGE);
    }

    // 403: usuario autenticado, mas sem permissao para a rota.
    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {
        write(response, HttpServletResponse.SC_FORBIDDEN, FORBIDDEN_MESSAGE);
    }

    // As mensagens sao fixas (sem dados do usuario), entao montar o JSON a mao e seguro.
    private static void write(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"mensagem\":\"" + message + "\",\"dados\":null}");
    }
}
