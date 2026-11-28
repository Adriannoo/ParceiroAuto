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
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expirationMs))
                .signWith(key)
                .compact();
    }

    // Devolve o id do usuario se o token for valido.
    // Assinatura errada, token adulterado, expirado ou malformado: Optional vazio (vira 401).
    public Optional<Long> extractUserId(String token) {
        try {
            String subject = Jwts.parser().verifyWith(key).build()
                    .parseSignedClaims(token)
                    .getPayload()
                    .getSubject();
            return Optional.of(Long.valueOf(subject));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
