# 05 · Modelo de Dados (MER)

Este documento é a base das migrações Flyway. **Nenhuma tabela é criada sem estar aqui.**

## 1. Decisões de modelagem

| # | Decisão | Motivo |
|---|---|---|
| D1 | **Catálogo `exam_types` separado da oferta `exams`.** | A comparação exige saber que "Hemograma" da clínica A e "Hemograma Completo" da clínica B são o mesmo exame. Comparar por texto livre quebra com qualquer variação de grafia. Com o catálogo, a busca agrupa por tipo e a média local é exata (RN09, RN14). |
| D2 | **`favorites` aponta para `exam_types`.** | O paciente quer acompanhar "o menor preço de Hemograma", não uma oferta específica (RN23). |
| D3 | **Horários em `clinic_operating_hours`** (um intervalo por dia da semana). | Permite calcular "aberto agora" e "atende hoje" (RN22). Um texto livre não permite. |
| D4 | **`price_history` registra cada mudança de preço.** | Base da lista de histórico de preço no detalhe do exame (UC08). Tabela *append-only*. |
| D5 | **`contact_events` só conta os cliques no WhatsApp.** | Alimenta o painel da clínica. `estimated_savings` ficou na tabela, sempre 0; a economia deixou de existir no produto. |
| D6 | **Desnormalização controlada** de `clinics.rating` e `clinics.review_count`. | A listagem lê a nota em toda busca; recalcular por `AVG()` a cada leitura é caro. Mantida na mesma transação da avaliação (RN27). |
| D7 | **Chaves primárias UUID** geradas pelo banco. | Não expõe contagem de registros nem permite adivinhar ids sequenciais (reduz risco de IDOR). |
| D8 | **Dinheiro em `NUMERIC(10,2)`**, nunca `FLOAT`. | Evita erro de arredondamento binário (RN11). |
| D9 | **Datas em `TIMESTAMPTZ` (UTC).** A conversão para `America/Recife` é feita na aplicação. | Evita ambiguidade de fuso e horário de verão. |
| D10 | **Enums como `VARCHAR` + `CHECK`**, não tipo `ENUM` do PostgreSQL. | Alterar `ENUM` exige migração mais invasiva; `CHECK` troca com um `ALTER`. |
| D11 | **Sem cálculo de distância.** | Removido da busca e do detalhe; `latitude` e `longitude` seguem na clínica só para o mapa. |
| D12 | **Sem exclusão física de avaliações e contatos de usuários**: `ON DELETE SET NULL` em `contact_events.user_id`. | Preserva métricas agregadas após a exclusão de conta (RF20). |
| D13 | **Sem refresh token.** | Não é requisito da avaliação; a biometria só desbloqueia o token salvo no aparelho. |
| D15 | **`password_reset_tokens` guarda só o hash do código.** | Código de 6 dígitos, 30 minutos, uso único (UC14). |
| D16 | **`consents` registra o aceite dos termos (tipo, versão, data).** | LGPD no cadastro (UC01). |
| D17 | **`data_requests` registra exportações e exclusões de dados.** | `ON DELETE SET NULL`: o pedido sobrevive à exclusão da conta, sem identificá-la (UC15 e UC16). |
| D14 | **A oferta pode substituir a descrição genérica do catálogo.** | Cada clínica apresenta a descrição do seu próprio serviço sem quebrar a comparação por tipo de exame. |
| D15 | **Aberturas de detalhes ficam em `exam_view_events`.** | Permite medir visualizações anônimas e autenticadas por clínica sem contar consultas da busca como abertura. |

## 2. Modelo conceitual

Entidades e relacionamentos, sem atributos.

```mermaid
erDiagram
    USER ||--o{ FAVORITE : "salva"
    USER ||--o{ REVIEW : "escreve"
    USER |o--o{ CONTACT_EVENT : "gera"
    EXAM_TYPE ||--o{ FAVORITE : "é salvo em"
    EXAM_TYPE ||--o{ EXAM : "é ofertado como"
    CLINIC ||--o{ EXAM : "oferta"
    CLINIC ||--o{ REVIEW : "recebe"
    CLINIC ||--o{ CLINIC_OPERATING_HOURS : "funciona em"
    EXAM ||--o{ PRICE_HISTORY : "tem"
    EXAM ||--o{ CONTACT_EVENT : "motiva"
    EXAM ||--o{ EXAM_VIEW_EVENT : "recebe aberturas"
    EXAM_TYPE ||--o{ EXAM_TYPE_ALIAS : "tem nomes populares"
    USER |o--o| CLINIC : administra
```

**Cardinalidades:**
- Um usuário favorita vários tipos de exame, e um tipo é favoritado por vários usuários (N:N resolvido por `favorites`).
- Uma clínica tem várias ofertas; cada oferta pertence a uma clínica e a um tipo de exame.
- Um usuário avalia uma clínica no máximo uma vez (N:N com restrição de unicidade em `reviews`).
- Um contato pode ser anônimo (`user_id` nulo, para visitantes).
- `USER |o--o| CLINIC` é o vínculo opcional do gerente com uma única clínica, usado na autorização das rotas de gestão.

## 3. Modelo lógico

```mermaid
erDiagram
    users {
        uuid id PK
        varchar phone UK "somente dígitos, DDI 55"
        varchar cpf UK "11 dígitos"
        varchar email UK "único sem caixa"
        varchar password_hash "BCrypt"
        varchar full_name
        varchar role "PATIENT | CLINIC_MANAGER | ADMIN"
        date birth_date
        varchar avatar_url "opcional"
        timestamptz created_at
        timestamptz updated_at
    }

    clinics {
        uuid id PK
        uuid owner_user_id FK "opcional, gerente da clínica"
        varchar name
        text description
        varchar address
        varchar neighborhood
        varchar city "padrão Surubim"
        char state "padrão PE"
        numeric latitude "9,6"
        numeric longitude "9,6"
        varchar phone_number
        varchar whatsapp_number "somente dígitos"
        varchar logo_url
        numeric rating "0 a 5, 1 casa"
        int review_count
        int patient_count
        boolean is_verified
        timestamptz created_at
        timestamptz updated_at
    }

    clinic_operating_hours {
        uuid id PK
        uuid clinic_id FK
        smallint day_of_week "1 seg a 7 dom (ISO)"
        time opens_at
        time closes_at
    }

    exam_types {
        uuid id PK
        varchar name UK
        varchar slug UK
        varchar category "SANGUE | RAIO_X | CONSULTAS | CARDIO | ULTRASSOM"
        text description
        timestamptz created_at
    }

    exam_type_aliases {
        uuid id PK
        uuid exam_type_id FK
        varchar alias
    }

    exams {
        uuid id PK
        uuid clinic_id FK
        uuid exam_type_id FK
        numeric price "10,2"
        text description "opcional, sobrescreve descrição genérica"
        varchar preparation
        varchar payment_methods
        boolean available
        timestamptz created_at
        timestamptz updated_at
    }

    favorites {
        uuid user_id PK, FK
        uuid exam_type_id PK, FK
        timestamptz created_at
    }

    reviews {
        uuid id PK
        uuid clinic_id FK
        uuid user_id FK
        smallint rating "1 a 5"
        varchar comment "até 1000"
        timestamptz created_at
        timestamptz updated_at
    }

    price_history {
        uuid id PK
        uuid exam_id FK
        numeric price "10,2"
        timestamptz recorded_at
    }

    contact_events {
        uuid id PK
        uuid exam_id FK
        uuid user_id FK "nulo para visitante"
        numeric price_at_contact "10,2"
        numeric estimated_savings "10,2"
        timestamptz created_at
    }

    exam_view_events {
        uuid id PK
        uuid exam_id FK
        timestamptz created_at
    }

    users |o--o| clinics : "owner_user_id"
    clinics ||--o{ clinic_operating_hours : "clinic_id"
    clinics ||--o{ exams : "clinic_id"
    exam_types ||--o{ exams : "exam_type_id"
    exam_types ||--o{ exam_type_aliases : "exam_type_id"
    users ||--o{ favorites : "user_id"
    exam_types ||--o{ favorites : "exam_type_id"
    clinics ||--o{ reviews : "clinic_id"
    users ||--o{ reviews : "user_id"
    exams ||--o{ price_history : "exam_id"
    exams ||--o{ contact_events : "exam_id"
    exams ||--o{ exam_view_events : "exam_id"
    users |o--o{ contact_events : "user_id"
```

## 4. Restrições e índices

| Tabela | Restrição / índice | Para quê |
|---|---|---|
| `users` | `UNIQUE (phone)` | RN01 |
| `users` | `UNIQUE (lower(email)) WHERE email IS NOT NULL` | RN04 |
| `users` | `UNIQUE (cpf) WHERE cpf IS NOT NULL` | RN37 |
| `users` | `CHECK (role IN ('PATIENT','CLINIC_MANAGER','ADMIN'))` | RN05 |
| `clinics` | `CHECK (rating BETWEEN 0 AND 5)` | Integridade |
| `clinics` | `owner_user_id` com `ON DELETE SET NULL` | Excluir o gestor não apaga a clínica |
| `clinics` | índice único parcial em `owner_user_id` | Um gerente administra no máximo uma clínica |
| `clinic_operating_hours` | `UNIQUE (clinic_id, day_of_week, opens_at)`, `CHECK (day_of_week BETWEEN 1 AND 7)`, `CHECK (closes_at > opens_at)` | RN22 |
| `exam_types` | `UNIQUE (slug)`, `UNIQUE (name)`, `CHECK (category IN (...))` | RN09, RN10 |
| `exams` | `UNIQUE (clinic_id, exam_type_id)` | RN09 |
| `exams` | `CHECK (price >= 0)` | RN11 |
| `exams` | índice `(exam_type_id, price) WHERE available` | Comparação por tipo ordenada por preço |
| `exams` | índice `(clinic_id)` | Ofertas de uma clínica |
| `favorites` | PK `(user_id, exam_type_id)` | RN23: idempotência e unicidade |
| `reviews` | `UNIQUE (user_id, clinic_id)`, `CHECK (rating BETWEEN 1 AND 5)` | RN25, RN26 |
| `reviews` | índice `(clinic_id, created_at DESC)` | Listagem de avaliações |
| `price_history` | índice `(exam_id, recorded_at DESC)` | Lista de histórico e último preço |
| `contact_events` | índice `(created_at DESC)` e `(exam_id, created_at DESC)` | Cliques por clínica e período (painel da clínica) |
| `contact_events` | índice `(user_id)` | Vínculo com o paciente |
| `password_reset_tokens` | `UNIQUE (token_hash)`, índice `(user_id)` | UC14 |
| `consents` | `UNIQUE (user_id, type, version)` | UC01 (LGPD) |
| `data_requests` | `CHECK (type IN ('EXPORT','DELETE'))`, índice `(user_id)` | UC15 e UC16 |
| `exam_view_events` | índice `(exam_id, created_at DESC)` | Contagem de aberturas por clínica e período |

**Extensões:** `unaccent` (busca sem acento, RN16) e `pgcrypto` ou `gen_random_uuid()` nativo (PostgreSQL ≥ 13).

## 5. Dicionário de dados

### `users`
| Coluna | Tipo | Nulo | Observação |
|---|---|---|---|
| id | uuid | não | PK, `gen_random_uuid()` |
| phone | varchar(13) | não | `5581998765432` |
| cpf | varchar(11) | sim | só dígitos; obrigatório no cadastro (nulo apenas nos dados de demonstração) |
| email | varchar(255) | sim | |
| password_hash | varchar(100) | não | BCrypt |
| full_name | varchar(120) | não | |
| role | varchar(20) | não | padrão `PATIENT` |
| birth_date | date | sim | não pode ser futura |
| avatar_url | varchar(500) | sim | |
| created_at, updated_at | timestamptz | não | `now()` |

### `clinics`
| Coluna | Tipo | Nulo | Observação |
|---|---|---|---|
| id | uuid | não | PK |
| owner_user_id | uuid | sim | FK `users` |
| name | varchar(150) | não | |
| description | text | sim | |
| address, neighborhood | varchar | não, sim | |
| city, state | varchar, char(2) | não | padrão Surubim, PE |
| latitude, longitude | numeric(9,6) | sim | usados no mapa |
| phone_number | varchar(20) | sim | |
| whatsapp_number | varchar(15) | não | só dígitos |
| logo_url | varchar(500) | sim | |
| rating | numeric(2,1) | não | padrão 0 |
| review_count, patient_count | int | não | padrão 0 |
| is_verified | boolean | não | padrão false |

### `exam_types` e `exams`
| Coluna | Tipo | Nulo | Observação |
|---|---|---|---|
| exam_types.name | varchar(150) | não | Ex.: "Ultrassom Abdominal Total" |
| exam_types.slug | varchar(150) | não | `ultrassom-abdominal-total` |
| exam_types.category | varchar(20) | não | enum |
| exam_types.description | text | sim | explicação genérica do procedimento |
| exams.price | numeric(10,2) | não | |
| exams.description | text | sim | descrição da oferta; quando nula, usa `exam_types.description` |
| exams.preparation | varchar(255) | sim | "Jejum 8h • Laudo em 24h" |
| exams.payment_methods | varchar(255) | sim | |
| exams.available | boolean | não | padrão true |

## 6. Consultas críticas

**Comparação de um exame (UC03):** ofertas do tipo, com a média de preço.

```sql
SELECT e.id, c.name, e.price,
       AVG(e.price) OVER (PARTITION BY e.exam_type_id) AS average_price
FROM exams e JOIN clinics c ON c.id = e.clinic_id
WHERE e.exam_type_id = :type AND e.available
ORDER BY e.price;
```

**Histórico de preço (UC08):** as 10 últimas mudanças da oferta.

```sql
SELECT price, recorded_at FROM price_history
WHERE exam_id = :exam ORDER BY recorded_at DESC LIMIT 10;
```

## 7. Normalização

O modelo está na **3ª forma normal**, com uma desnormalização deliberada (D6). Atributos da oferta (`price`, `preparation`) dependem da chave `(clinic, tipo)`, e atributos do tipo (`name`, `category`) dependem só do tipo, o que elimina a repetição do nome do exame em cada clínica.

## 8. Migrações implementadas

| Versão | Arquivo | Conteúdo |
|---|---|---|
| V1 | `V1__create_users.sql` | Extensão `unaccent`, tabela `users`, índice único de e-mail sem caixa |
| V2 | `V2__create_clinics.sql` | `clinics`, `clinic_operating_hours` |
| V3 | `V3__create_exam_types_and_exams.sql` | `exam_types`, `exams` (oferta) e índices de comparação |
| V4 | `V4__create_engagement_tables.sql` | `favorites`, `reviews`, `price_history`, `contact_events` |
| V5 | `V5__seed_demo_data.sql` | 6 clínicas, horários, 18 tipos de exame, 31 ofertas, histórico de preço e contatos de exemplo |
| V6 | `V6__seed_demo_reviews.sql` | 5 pacientes de demonstração (sem login) e 21 avaliações; recalcula `rating` e `review_count` das clínicas |
| V7 | `V7__add_cpf_to_users.sql` | Coluna `cpf` e índice único parcial |
| V8 | `V8__surubim_demo_clinics.sql` | Clínicas de demonstração ambientadas em Surubim, com nomes e bairros alterados |
| V9 | `V9__exam_type_aliases.sql` | Tabela `exam_type_aliases` com os nomes populares dos exames |
| V10 | `V10__clinic_management_and_exam_views.sql` | Descrição por oferta, vínculo único de gerente e eventos de abertura dos detalhes |
| V11 | `V11__rbac.sql` | Cargos, permissões, contas internas e auditoria (ver 8.1) |
| V12 | `V12__password_reset_tokens.sql` | `password_reset_tokens` (recuperar senha) |
| V13 | `V13__consents.sql` | `consents` (aceite dos termos, LGPD) |
| V14 | `V14__data_requests.sql` | `data_requests` (pedidos de exportação e exclusão) |

O banco tem **14 tabelas de domínio** (as 3 últimas vieram na Entrega 3: `password_reset_tokens`, `consents`, `data_requests`): `users`, `clinics`, `clinic_operating_hours`, `exam_types`, `exam_type_aliases`, `exams`, `favorites`, `reviews`, `price_history`, `contact_events` e `exam_view_events`. As aberturas são eventos por requisição bem-sucedida a `GET /exams/{id}`, não usuários únicos; contatos são contados por solicitação de redirecionamento ao WhatsApp.

`price_history` recebe uma linha por oferta no seed e uma nova linha quando a clínica altera o preço.

## 8.1 RBAC (V11)

`positions` (cargo e `visibility_scope`: `all` ou `own_clinic`), `permissions` (`resource`, `action`), `position_permissions` (N:N), `internal_users` (conta → cargo → clínica; `clinic_id` nulo só para escopo `all`) e `permission_audit_logs`. `clinics.owner_user_id` não é mais usado.

## 9. Tabelas futuras

`refresh_tokens`, `password_reset_tokens`, `search_history`, `consents`.
