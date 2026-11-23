# 06 · Arquitetura

## 1. Estilo arquitetural

**Pacotes por funcionalidade, cada um com um controller e um service.** O controller recebe o HTTP, valida a entrada (Bean Validation) e devolve `record`s em JSON. O service guarda as regras de negócio e acessa o banco só por repositórios do Spring Data JPA. As entidades mapeiam as tabelas e guardam as chaves estrangeiras como `UUID`, sem `@ManyToOne`: cada consulta deixa claro o que busca. Consultas com funções de janela e `unaccent` ficam em `@Query` nativa, com projeções por interface. Não há DTOs intermediários nem interfaces de service.

```mermaid
flowchart LR
    APP["App / cliente HTTP"] --> C["Controller<br/>(rotas, validação, JSON)"]
    C --> S["Service<br/>(regras de negócio)"]
    S --> R["Repository<br/>(Spring Data JPA)"]
    R --> DB[("PostgreSQL")]
    C -.-> COMMON["common<br/>(erros, JWT, paginação, site)"]
    S -.-> COMMON
```

## 2. Pacotes

```
br.com.clinics
├── ClinicsBackendApplication.java
├── common/        ApiException, ErrorHandler (RFC 9457), Page, SecurityConfig (JWT e regras de acesso),
│                  WebConfig (site, PWA, avatares, APK e relógio), OpenApiConfig (Swagger em snake_case)
├── user/          UserController, UserService       cadastro (com aceite LGPD), login, perfil, foto e senha
│                  PasswordResetService              recuperar senha (código de uso único)
│                  AccountDataService                LGPD: exportar dados e excluir conta
│                  User, PasswordResetToken, Consent e seus repositórios
├── catalog/       CatalogController, CatalogService busca, detalhes, link do WhatsApp (conta o clique),
│                  Category, Clinic, OperatingHours, perfil da clínica, histórico de preço e bairros
│                  Exam, ExamType, ContactEvent,
│                  ExamViewEvent e seus repositórios
├── engagement/    EngagementController,             favoritos e avaliações
│                  EngagementService, Favorite,
│                  Review e seus repositórios
├── access/        AccessController, AccessService   RBAC: cargos, permissões, contas internas e auditoria
│                  Position, Permission, InternalUser,
│                  AuditLog e seus repositórios
└── clinicadmin/   ClinicAdminController,            painel do gestor da clínica
                   ClinicAdminService, PriceHistory,
                   PriceHistoryRepository
```

Cada pacote se lê de cima para baixo: o controller mostra as rotas e o formato do JSON; o service mostra as regras; os repositórios mostram as consultas.

## 3. Rotas por controller

| Controller | Rotas | UC |
|---|---|---|
| `UserController` | `POST /auth/register`, `POST /auth/login`, `POST /auth/forgot-password`, `POST /auth/reset-password`, `GET/PUT /me`, `PUT /me/avatar`, `PUT /me/password`, `GET /me/data`, `DELETE /me` | UC01, UC02, UC11, UC12, UC14 a UC16 |
| `CatalogController` | `GET /exams/search`, `GET /exams/{id}`, `GET /exams/{id}/price-history`, `POST /exams/{id}/contacts`, `GET /clinics/{id}`, `GET /neighborhoods` | UC03 a UC05, UC07, UC08 |
| `EngagementController` | `PUT/DELETE /me/favorites/{examTypeId}`, `GET /me/favorites`, `GET /clinics/{id}/reviews`, `GET/PUT /clinics/{id}/reviews/me` | UC09, UC10 |
| `AccessController` | `GET /me/access`, `GET /admin/accounts`, `PUT /admin/accounts/{id}/position`, `GET /admin/positions`, `PUT/DELETE /admin/positions/{id}/permissions/{permissionId}` | UC18 |
| `ClinicAdminController` | `GET /clinic/me/dashboard`, `GET /clinic/me/exam-catalog`, `GET/POST /clinic/me/exams`, `PUT/DELETE /clinic/me/exams/{id}` | gestão da clínica |
| `WebConfig` | `/`, `/app/`, `/docs`, `/files/avatars/**`, `/download/clinics.apk` | site e download |

Todas as rotas da API ficam sob `/api/v1`. A referência completa está em `07-referencia-da-api.md`.

## 4. Onde estão as regras

| Regra | Onde |
|---|---|
| Telefone, CPF, senha, e-mail, data de nascimento, foto (RN01–RN03, RN32–RN34, RN37) | `UserService` (seção "regras de formato") |
| Login sem revelar se o telefone existe (RN06) e JWT com `sub`, `role` e `exp` (RN07) | `UserService.login` e `issueToken` |
| Preço médio local (RN14) | SQL `OFFERS` em `ExamRepository` e record `Offer` em `CatalogService` |
| Busca sem acento e por apelido (RN16, RN39), filtros, ordenação e paginação (RN17, RN21) | `CatalogService.search` |
| "Aberta agora" (RN22) | `OperatingHours.covers` |
| Link do WhatsApp e contagem do clique (RN28, RN29) | `CatalogService.contact` |
| Código de recuperação de senha: 6 dígitos, 30 min, uso único (RN41, RN42) | `PasswordResetService` |
| Aceite dos termos no cadastro (RN40) | `UserService.register` |
| Exportar dados e excluir conta, com registro do pedido (RN43, RN44) | `AccountDataService` |
| Cargos e permissões (RBAC) | `AccessService` e `SecurityConfig` |
| Avaliação única por paciente e clínica (`ON CONFLICT`), nota da clínica atualizada na mesma transação com a linha travada (RN25–RN27) | `EngagementService.submitReview` |
| Nome abreviado do autor nas avaliações (LGPD) | `EngagementService.abbreviate` |
| Gestor só altera ofertas da própria clínica; histórico de preço | `ClinicAdminService` |
| Quem acessa o quê (público, paciente, gestor) | `SecurityConfig` |

## 4.1 Diagrama de classes (domínio)

```mermaid
classDiagram
    class User { UUID id; phone; cpf; email; role; passwordHash }
    class PasswordResetToken { tokenHash; expiresAt; usedAt }
    class Consent { type; version; acceptedAt }
    class Clinic { name; address; neighborhood; rating; reviewCount }
    class OperatingHours { dayOfWeek; opensAt; closesAt }
    class ExamType { name; slug; category }
    class Exam { price; preparation; paymentMethods; available }
    class PriceHistory { price; recordedAt }
    class Favorite { createdAt }
    class Review { rating; comment }
    class ContactEvent { priceAtContact; createdAt }
    class ExamViewEvent { createdAt }
    class Position { name; visibilityScope }
    class Permission { resource; action }
    class InternalUser { clinicId }
    class AuditLog { action; createdAt }

    User "1" --> "*" PasswordResetToken
    User "1" --> "*" Consent
    User "1" --> "*" Favorite
    User "1" --> "*" Review
    User "1" --> "0..1" InternalUser
    Clinic "1" --> "*" OperatingHours
    Clinic "1" --> "*" Exam
    Clinic "1" --> "*" Review
    ExamType "1" --> "*" Exam
    ExamType "1" --> "*" Favorite
    Exam "1" --> "*" PriceHistory
    Exam "1" --> "*" ContactEvent
    Exam "1" --> "*" ExamViewEvent
    InternalUser "*" --> "1" Position
    Position "*" --> "*" Permission
    InternalUser "1" --> "*" AuditLog
```

A tabela `data_requests` (pedidos LGPD) é registrada por `AccountDataService` e não tem entidade JPA; o vínculo com `User` é nulo depois da exclusão.

## 5. Decisões técnicas

| Preocupação | Escolha | Por quê |
|---|---|---|
| Framework | Spring Boot 4.1, Java 25 | Plataforma do curso; Java 25 é LTS |
| Acesso a dados | Spring Data JPA (`JpaRepository`), com `ddl-auto: validate` | Um jeito só de falar com o banco; o que o JPQL não cobre (funções de janela, `unaccent`) usa `@Query` nativa. Sem `hibernate.jdbc.time_zone`, para não deslocar as colunas `TIME` dos horários |
| Migrações | Flyway | Esquema versionado; o código não cria nem altera tabelas |
| JWT | Spring Security OAuth2 Resource Server (Nimbus), HS256 | Validação mantida pelo Spring, sem biblioteca extra |
| Senhas | BCrypt, custo 10 | RNF01 |
| Erros | `ProblemDetail` (RFC 9457) com `code` estável | RNF07; o app trata pelo `code` |
| JSON | `snake_case` global no Jackson | Contrato combinado com o app |
| Documentação da API | springdoc-openapi | Swagger UI em `/docs` e contrato em `/v3/api-docs` |
| Testes | JUnit 5, MockMvc, Testcontainers | Testes pela API com PostgreSQL real |

## 6. Testes

Os testes exercitam a API de fora, como o app faz: `@SpringBootTest` + MockMvc + PostgreSQL real (Testcontainers). As regras são verificadas pelo comportamento dos endpoints; só os limites exatos de cálculo têm teste de unidade (`CatalogRulesTest`). Detalhes em `10-testes-e-rastreabilidade.md`.

## 7. Histórico

- Começou com arquitetura hexagonal por módulos.
- Em outubro de 2026 virou camadas (controller → service → repository, com ArchUnit).
- Em 27/10/2026 foi reescrito no formato atual, mais simples: de 100 para 35 arquivos Java (de ~3.900 para ~2.800 linhas), com pacotes por funcionalidade, entidades e repositórios Spring Data JPA, e sem testes de arquitetura. O contrato da API (rotas, JSON e códigos de erro) não mudou: os mesmos testes de integração passam nas duas versões. O código anterior está na branch `legado` e na tag `legado-2026-10-27`.
