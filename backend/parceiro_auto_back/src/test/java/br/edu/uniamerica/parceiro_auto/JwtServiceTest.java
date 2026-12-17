package br.edu.uniamerica.parceiro_auto;

import br.edu.uniamerica.parceiro_auto.entity.User;
import br.edu.uniamerica.parceiro_auto.security.JwtService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import static org.assertj.core.api.Assertions.*;

class JwtServiceTest {
    private static final String SECRET = "segredo-de-teste-com-mais-de-32-caracteres";
    private static final long ONE_HOUR = 3_600_000L;

    private final JwtService service = new JwtService(SECRET, ONE_HOUR);

    @Test
    void generatesTokenWithUserIdAndExpiration() {
        // Act
        String token = service.generateToken(user(5L));

        // Assert: le o token com a mesma chave para conferir as claims.
        Claims claims = Jwts.parser().verifyWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .build().parseSignedClaims(token).getPayload();
        assertThat(claims.getSubject()).isEqualTo("5");
        assertThat(claims.get("login", String.class)).isEqualTo("aluno");
        assertThat(claims.getExpiration().getTime() - claims.getIssuedAt().getTime()).isEqualTo(ONE_HOUR);
        assertThat(service.extractSession(token)).contains(new JwtService.Session(5L, 0));
    }

    @Test
    void rejectsTokenSignedWithAnotherSecret() {
        // Arrange
        String token = new JwtService("outro-segredo-tambem-com-32-caracteres!!", ONE_HOUR).generateToken(user(5L));

        // Act & Assert
        assertThat(service.extractSession(token)).isEmpty();
    }

    @Test
    void rejectsExpiredToken() {
        // Arrange: token assinado corretamente, mas que expirou ha 1 minuto.
        Date past = new Date(System.currentTimeMillis() - 60_000);
        String token = Jwts.builder().subject("5").issuedAt(new Date(past.getTime() - ONE_HOUR)).expiration(past)
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).compact();

        // Act & Assert
        assertThat(service.extractSession(token)).isEmpty();
    }

    @Test
    void carriesTheSessionVersionAndTreatsOldTokensWithoutItAsVersionZero() {
        User user = user(5L);
        user.setSessionVersion(3);
        assertThat(service.extractSession(service.generateToken(user))).contains(new JwtService.Session(5L, 3));

        String legacy = Jwts.builder().subject("5").expiration(new Date(System.currentTimeMillis() + ONE_HOUR))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).compact();
        assertThat(service.extractSession(legacy)).contains(new JwtService.Session(5L, 0));
    }

    @Test
    void rejectsTamperedToken() {
        // Arrange: troca o conteudo (usuario 6) mas mantem a assinatura do token do usuario 5.
        String[] original = service.generateToken(user(5L)).split("\\.");
        String[] other = service.generateToken(user(6L)).split("\\.");
        String tampered = other[0] + "." + other[1] + "." + original[2];

        // Act & Assert
        assertThat(service.extractSession(tampered)).isEmpty();
    }

    @Test
    void rejectsTokenWhoseSubjectIsNotANumber() {
        // Arrange
        String token = Jwts.builder().subject("admin").expiration(new Date(System.currentTimeMillis() + ONE_HOUR))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).compact();

        // Act & Assert
        assertThat(service.extractSession(token)).isEmpty();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"token-falso", "a.b.c"})
    void rejectsMalformedTokens(String token) {
        assertThat(service.extractSession(token)).isEmpty();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"curto-demais"})
    void refusesToStartWithWeakSecret(String secret) {
        assertThatThrownBy(() -> new JwtService(secret, ONE_HOUR))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 caracteres");
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1})
    void refusesToStartWithoutPositiveExpiration(long expiration) {
        assertThatThrownBy(() -> new JwtService(SECRET, expiration))
                .isInstanceOf(IllegalStateException.class);
    }

    private static User user(Long id) {
        User user = new User();
        user.setId(id);
        user.setLogin("aluno");
        return user;
    }
}
