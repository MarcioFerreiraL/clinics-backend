# 04 · Casos de Uso

## 1. Diagrama

O Mermaid não tem diagrama UML de casos de uso nativo. Usamos um `flowchart` com atores à esquerda e casos de uso como elipses, mantendo a semântica (`include` e `extend` como setas tracejadas).

```mermaid
flowchart LR
    V(["👤 Visitante"])
    P(["🧑 Paciente"])
    G(["🏥 Gerente / Admin"])

    subgraph SIS["Sistema Clinics"]
        direction TB
        UC01(["UC01 Cadastrar conta (com aceite LGPD)"])
        UC02(["UC02 Autenticar"])
        UC03(["UC03 Buscar e comparar exames"])
        UC04(["UC04 Ver detalhes do exame"])
        UC05(["UC05 Ver perfil da clínica"])
        UC07(["UC07 Contatar clínica por WhatsApp"])
        UC08(["UC08 Ver histórico de preço"])
        UC09(["UC09 Favoritar exames"])
        UC10(["UC10 Avaliar clínica"])
        UC11(["UC11 Gerenciar perfil"])
        UC12(["UC12 Alterar senha"])
        UC14(["UC14 Recuperar senha"])
        UC15(["UC15 Exportar meus dados"])
        UC16(["UC16 Excluir conta"])
        UC17(["UC17 Gerir clínica e ofertas"])
        UC18(["UC18 Gerir contas e permissões (RBAC)"])
    end

    V --> UC01
    V --> UC02
    V --> UC03
    V --> UC04
    V --> UC05
    V --> UC07
    V --> UC08
    V --> UC14
    P --> UC09
    P --> UC10
    P --> UC11
    P --> UC12
    P --> UC15
    P --> UC16
    P -. "é um" .-> V
    G --> UC17
    G --> UC18

    UC09 -. "«include»" .-> UC02
    UC10 -. "«include»" .-> UC02
    UC11 -. "«include»" .-> UC02
    UC12 -. "«include»" .-> UC02
    UC15 -. "«include»" .-> UC02
    UC16 -. "«include»" .-> UC02
    UC17 -. "«include»" .-> UC02
    UC18 -. "«include»" .-> UC02
    UC04 -. "«extend»" .-> UC03
    UC07 -. "«extend»" .-> UC04
    UC08 -. "«extend»" .-> UC04
    UC05 -. "«extend»" .-> UC04
```

*Leitura:* o paciente é um visitante que se autenticou, por isso herda tudo que o visitante faz. Os casos de uso que exigem identidade incluem UC02. O ator Gerente/Admin (UC17 e UC18) é a visão interna, mantida pela outra metade da dupla. A entrada por biometria é um recurso do app e não tem caso de uso próprio no back-end.

**Removidos nesta entrega:** ver exames em alta, ver economia (e o selo "Melhor preço"), distância até a clínica e o registro de contato com economia congelada.

## 2. Estado de implementação

| UC | Caso de uso | Back-end | Testes de integração |
|---|---|---|---|
| UC01 | Cadastrar conta (com aceite LGPD) | ✅ | `AuthIntegrationTest` |
| UC02 | Autenticar | ✅ | `AuthIntegrationTest` |
| UC03 | Buscar e comparar exames | ✅ | `SearchExamsIntegrationTest` |
| UC04 | Ver detalhes do exame | ✅ | `ExamAndClinicDetailsIntegrationTest` |
| UC05 | Ver perfil da clínica | ✅ | `ExamAndClinicDetailsIntegrationTest` |
| UC07 | Contatar clínica por WhatsApp | ✅ | `ContactLinkIntegrationTest` |
| UC08 | Ver histórico de preço | ✅ | `PriceHistoryIntegrationTest` |
| UC09 | Favoritar exames | ✅ | `FavoritesIntegrationTest` |
| UC10 | Avaliar clínica | ✅ | `ReviewsIntegrationTest` |
| UC11 | Gerenciar perfil | ✅ | `ProfileIntegrationTest` |
| UC12 | Alterar senha | ✅ | `ProfileIntegrationTest` |
| UC14 | Recuperar senha | ✅ | `PasswordResetIntegrationTest` |
| UC15 | Exportar meus dados | ✅ | `AccountDataIntegrationTest` |
| UC16 | Excluir conta | ✅ | `AccountDataIntegrationTest` |
| UC17 | Gerir clínica e ofertas | ✅ | `ClinicManagementIntegrationTest` |
| UC18 | Gerir contas e permissões | ✅ | `RbacIntegrationTest` |

Os exemplos de requisição e resposta de cada endpoint estão em [`07-referencia-da-api.md`](07-referencia-da-api.md) e os fluxos internos em [`08-diagramas-de-sequencia.md`](08-diagramas-de-sequencia.md).

## 3. Especificação resumida

| UC | Nome | Ator | Pré-condição | Fluxo principal | Fluxos alternativos | Regras | Endpoint |
|---|---|---|---|---|---|---|---|
| UC01 | RF01 | HU01 | RN01–RN05 |
| UC02 | RF02 | HU02 | RN06–RN07 |
| UC03 | Buscar e comparar exames | Visitante | – | Informa termo, categoria e ordenação → recebe página de ofertas com a média de preço | Sem resultados (lista vazia) | RN12, RN14, RN16, RN17, RN20, RN21 | `GET /api/v1/exams/search` |
| UC04 | RF05 | HU05 | RN22 |
| UC05 | RF06 | HU06 | RN22 |
| UC07 | Contatar clínica por WhatsApp | Visitante | Oferta disponível | Toca no botão → conta o clique → recebe o link | Oferta inexistente (404) | RN28, RN29 | `POST /api/v1/exams/{id}/contacts` |
| UC08 | Ver histórico de preço | Visitante | Oferta existe | Abre o detalhe → recebe as últimas mudanças de preço | Oferta inexistente (404) | RN45 | `GET /api/v1/exams/{id}/price-history` |
| UC09 | RF08, RF13, RF17 | HU10, HU17 | RN23 |
| UC10 | RF09 | HU11 | RN25–RN27 |
| UC11 | RF12, RF16 | HU12, HU16 | RN32–RN36 |
| UC12 | RF12 | HU13 | RN03, RN08 |
| UC14 | Recuperar senha | Visitante | Conta existente | Informa o celular → recebe código (log do servidor) → informa código e nova senha | Código inválido ou expirado (400) | RN41, RN42 | `POST /api/v1/auth/forgot-password`, `POST /api/v1/auth/reset-password` |
| UC15 | Exportar meus dados | Paciente | Autenticado | Pede os dados → recebe perfil, consentimentos, favoritos, avaliações e contatos | – | RN44 | `GET /api/v1/me/data` |
| UC16 | Excluir conta | Paciente | Autenticado | Informa a senha → conta e dados dependentes são apagados | Senha errada (400); conta não paciente (400) | RN43, RN44 | `DELETE /api/v1/me` |
| UC17 | Gerir clínica e ofertas | Gerente / Admin | Cargo com permissão | Consulta painel, cadastra, edita e desativa ofertas da clínica | Fora do escopo da clínica (404); sem permissão (403) | RBAC | `GET/POST/PUT/DELETE /api/v1/clinic/me/...` |
| UC18 | Gerir contas e permissões | Admin | Permissão `conta.gerenciar` | Lista contas, troca cargo, concede ou retira permissões | Sem permissão (403) | RBAC | `GET/PUT /api/v1/admin/...` |

## 4. Matriz de rastreabilidade

| Caso de uso | Requisitos | Histórias | Regras |
|---|---|---|---|
| UC01 | RF01, RF20 | HU01, HU20 | RN01–RN05, RN40 |
| UC02 | RF02 | HU02 | RN06–RN07 |
| UC03 | RF03, RF04 | HU03, HU04 | RN12, RN14, RN16–RN17, RN20–RN21 |
| UC04 | RF05 | HU05 | RN22 |
| UC05 | RF06 | HU06 | RN22 |
| UC07 | RF10 | HU08 | RN28–RN29 |
| UC08 | RF13, RF24 | HU25 | RN45 |
| UC09 | RF08 | HU10 | RN23 |
| UC10 | RF09 | HU11 | RN25–RN27 |
| UC11 | RF12, RF16 | HU12, HU16 | RN32–RN36 |
| UC12 | RF12 | HU13 | RN03, RN08 |
| UC14 | RF18 | HU18 | RN41–RN42 |
| UC15 | RF20 | HU20 | RN44 |
| UC16 | RF20 | HU20 | RN43–RN44 |
| UC17 | RF21 | — | RBAC |
| UC18 | RF21 | — | RBAC |

> O reconhecimento por voz (HU15, RF15) e a biometria (HU22, RF23) são recursos do app e não exigem endpoint próprio.
