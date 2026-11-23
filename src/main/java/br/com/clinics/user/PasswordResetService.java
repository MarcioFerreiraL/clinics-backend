package br.com.clinics.user;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;

import br.com.clinics.common.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Recuperação de senha. Não há envio de SMS/e-mail ainda: o código é registrado no log do servidor
 * (uso de desenvolvimento e demonstração). A resposta de {@link #request} nunca revela se a conta existe.
 */
@Service
public class PasswordResetService {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);
    private static final Duration VALIDITY = Duration.ofMinutes(30);

    private final UserRepository users;
    private final PasswordResetTokenRepository tokens;
    private final UserService userService;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public PasswordResetService(UserRepository users, PasswordResetTokenRepository tokens, UserService userService,
            Clock clock) {
        this.users = users;
        this.tokens = tokens;
        this.userService = userService;
        this.clock = clock;
    }

    @Transactional
    public void request(String rawPhone) {
        String phone = UserService.parsePhone(rawPhone);
        users.findByPhone(phone).ifPresent(user -> {
            String code = "%06d".formatted(random.nextInt(1_000_000));
            Instant now = clock.instant();
            tokens.save(new PasswordResetToken(user.id(), hash(code), now.plus(VALIDITY), now));
            log.info("Código de redefinição de senha para {}: {} (vale 30 minutos)", phone, code);
        });
    }

    @Transactional
    public void reset(String code, String newPassword) {
        Instant now = clock.instant();
        PasswordResetToken token = tokens.findByTokenHash(hash(code == null ? "" : code.trim()))
                .filter(t -> t.isUsable(now))
                .orElseThrow(() -> ApiException.badRequest("INVALID_RESET_CODE", "Código inválido ou expirado."));
        userService.resetPassword(token.userId(), newPassword);
        token.markUsed(now);
        tokens.save(token);
    }

    private static String hash(String code) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(code.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
