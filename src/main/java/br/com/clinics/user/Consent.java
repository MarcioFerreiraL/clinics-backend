package br.com.clinics.user;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Registro do aceite dos termos de uso e da política de privacidade (LGPD). */
@Entity
@Table(name = "consents")
public class Consent {

    /** Versão atual do texto dos termos; muda quando o texto mudar. */
    public static final String CURRENT_VERSION = "1.0";
    public static final String TERMS_AND_PRIVACY = "TERMS_AND_PRIVACY";

    @Id
    private UUID id;
    private UUID userId;
    private String type;
    private String version;
    private Instant acceptedAt;

    protected Consent() {
    }

    Consent(UUID userId, String type, String version, Instant acceptedAt) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.type = type;
        this.version = version;
        this.acceptedAt = acceptedAt;
    }
}
