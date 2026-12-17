package br.edu.uniamerica.parceiro_auto.security;

import br.edu.uniamerica.parceiro_auto.entity.User;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Optional;

// Gera e valida os tokens JWT. O token e assinado com HS256 usando o segredo da variavel JWT_SECRET.
// Quem nao conhece o segredo nao consegue criar nem alterar um token valido.
@Service
public class JwtService {

    // HS256 exige chave de no minimo 256 bits (32 bytes).
    private static final int MIN_SECRET_BYTES = 32;
    // Versao da sessao: quando muda na conta (senha nova, "sair de todos"), os tokens antigos deixam de valer.
    static final String SESSION_CLAIM = "sv";

    public record Session(Long userId, int version) {
    }

    private final SecretKey key;
    private final long expirationMs;

    public JwtService(@Value("${jwt.secret}") String secret,
                      @Value("${jwt.expiration-ms}") long expirationMs) {
        // Falha ao iniciar a aplicacao em vez de rodar com um segredo fraco ou vazio.
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("JWT_SECRET precisa ter pelo menos 32 caracteres");
        }
        if (expirationMs <= 0) {
            throw new IllegalStateException("jwt.expiration-ms precisa ser maior que zero");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirationMs = expirationMs;
    }

    // Cria o token do usuario: "sub" = id, "iat" = emitido em, "exp" = expira em.
    public String generateToken(User user) {
        Date now = new Date();
        return Jwts.builder()
                .subject(String.valueOf(user.getId()))
                .claim("login", user.getLogin())
                .claim(SESSION_CLAIM, user.getSessionVersion())
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expirationMs))
                .signWith(key)
                .compact();
    }

    // Id e versao da sessao do token valido. Token antigo, sem a versao, conta como versao 0.
    public Optional<Session> extractSession(String token) {
        try {
            var claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
            Integer version = claims.get(SESSION_CLAIM, Integer.class);
            return Optional.of(new Session(Long.valueOf(claims.getSubject()), version == null ? 0 : version));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
