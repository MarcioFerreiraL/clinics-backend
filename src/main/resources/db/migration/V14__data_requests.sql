-- Registro dos pedidos LGPD (exportar dados, excluir conta). Sobrevive à exclusão da conta, sem identificá-la.
CREATE TABLE data_requests (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    UUID REFERENCES users (id) ON DELETE SET NULL,
    type       VARCHAR(10) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_data_requests_type CHECK (type IN ('EXPORT', 'DELETE'))
);

CREATE INDEX idx_data_requests_user ON data_requests (user_id);
