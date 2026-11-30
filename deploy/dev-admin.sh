#!/usr/bin/env bash
# Cria (ou reaproveita) uma conta de administrador SÓ para desenvolvimento local.
# Cadastra pela própria API (senha com hash normal) e promove no banco local.
# Uso: deploy/dev-admin.sh            (API em http://localhost:8080, banco do compose.yaml)
# Login no app: telefone (81) 99999-0000 e senha admin12345 (o login é por telefone, não por e-mail).
set -euo pipefail

BASE="${1:-http://localhost:8080}"
case "$BASE" in
  http://localhost:*|http://127.0.0.1:*) ;;
  *) echo "Recusado: este script é só para a API local (recebi $BASE)." >&2; exit 1 ;;
esac

PHONE="(81) 99999-0000"
EMAIL="loginadm@gmail.com"
PASSWORD="admin12345"

# Cadastro; se já existir, segue em frente (409).
code=$(curl -s -o /dev/null -w '%{http_code}' -X POST "$BASE/api/v1/auth/register" \
  -H 'Content-Type: application/json' \
  -d "{\"full_name\":\"Admin Dev\",\"phone\":\"$PHONE\",\"cpf\":\"529.982.247-25\",\"email\":\"$EMAIL\",\"birth_date\":\"1990-01-01\",\"password\":\"$PASSWORD\",\"accepted_terms\":true}")
case "$code" in
  201|200|409) ;;
  *) echo "Cadastro falhou (HTTP $code). A API está no ar em $BASE?" >&2; exit 1 ;;
esac

docker compose exec -T postgres psql -v ON_ERROR_STOP=1 -U clinics -d clinics <<SQL
UPDATE users SET role = 'ADMIN' WHERE lower(email) = '$EMAIL';
INSERT INTO internal_users (user_id, position_id, clinic_id)
SELECT u.id, (SELECT id FROM positions WHERE name = 'Administrador'), NULL
FROM users u WHERE lower(u.email) = '$EMAIL'
ON CONFLICT (user_id) DO UPDATE SET position_id = EXCLUDED.position_id, clinic_id = NULL;
SQL

echo "Pronto. Entre no app com o telefone $PHONE e a senha $PASSWORD."
