package br.com.clinics.user;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import br.com.clinics.common.ApiException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** LGPD: o titular exporta os próprios dados e exclui a conta. */
@Service
public class AccountDataService {

    private final UserRepository users;
    private final JdbcTemplate jdbc;
    private final BCryptPasswordEncoder passwords;

    public AccountDataService(UserRepository users, JdbcTemplate jdbc, BCryptPasswordEncoder passwords) {
        this.users = users;
        this.jdbc = jdbc;
        this.passwords = passwords;
    }

    @Transactional
    public Map<String, Object> export(UUID userId) {
        User user = users.findById(userId).orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "Conta não encontrada."));
        record(userId, "EXPORT");
        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("id", user.id());
        profile.put("full_name", user.fullName());
        profile.put("phone", UserService.formatPhone(user.phone()));
        profile.put("cpf", UserService.formatCpf(user.cpf()));
        profile.put("email", user.email());
        profile.put("birth_date", user.birthDate());
        profile.put("created_at", user.createdAt());

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("profile", profile);
        data.put("consents", jdbc.queryForList(
                "SELECT type, version, accepted_at FROM consents WHERE user_id = ? ORDER BY accepted_at", userId));
        data.put("favorites", jdbc.queryForList("""
                SELECT t.name AS exam, f.created_at FROM favorites f
                JOIN exam_types t ON t.id = f.exam_type_id WHERE f.user_id = ? ORDER BY f.created_at""", userId));
        data.put("reviews", jdbc.queryForList("""
                SELECT c.name AS clinic, r.rating, r.comment, r.created_at FROM reviews r
                JOIN clinics c ON c.id = r.clinic_id WHERE r.user_id = ? ORDER BY r.created_at""", userId));
        data.put("contacts", jdbc.queryForList(
                "SELECT price_at_contact, created_at FROM contact_events WHERE user_id = ? ORDER BY created_at", userId));
        return data;
    }

    /** Apaga a conta e tudo o que depende dela (favoritos, avaliações, consentimentos); contatos ficam anônimos. */
    @Transactional
    public void delete(UUID userId, String password) {
        User user = users.findById(userId).orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "Conta não encontrada."));
        if (!"PATIENT".equals(user.role())) {
            throw ApiException.badRequest("ACCOUNT_NOT_DELETABLE", "Só contas de paciente podem ser excluídas pelo app.");
        }
        if (password == null || !passwords.matches(password, user.passwordHash())) {
            throw ApiException.badRequest("INVALID_CURRENT_PASSWORD", "A senha está incorreta.");
        }
        record(userId, "DELETE");
        users.delete(user);
    }

    /** Guarda o pedido; ao excluir a conta, o vínculo com o usuário vira nulo e fica só o registro. */
    private void record(UUID userId, String type) {
        jdbc.update("INSERT INTO data_requests (user_id, type) VALUES (?, ?)", userId, type);
    }
}
