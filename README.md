# EventAPI

API REST para gestão de eventos, com convidados, fornecedores e itens de custo, além de
auditoria versionada dos dados do evento.

Construída com **Java 17** e **Spring Boot 4.1**, segue uma arquitetura em camadas
(Controller → Service → Repository) com DTOs, validação de entrada, migrations versionadas
e cobertura de testes automatizados.

## Tecnologias

- **Java 17** + **Spring Boot 4.1.4**
- **Spring Web**, **Spring Data JPA**, **Bean Validation**
- **PostgreSQL** como banco de dados
- **Flyway** para versionamento de schema
- **Hibernate Envers** para auditoria do histórico
- **MapStruct** para mapeamento Entity ↔ DTO, **Lombok**
- **springdoc-openapi** (Swagger UI)
- **Testcontainers** + **JUnit 6** para testes
- **Docker** (multi-stage) e **docker-compose**
- **GitHub Actions** para CI

## Arquitetura

```
com.project.EventAPI
├── audit/         Configuração de auditoria (AuditorAware, revisão, listener)
├── config/        Configurações (OpenAPI)
├── controller/    Endpoints REST
├── dto/           Records de request/response/update + mappers MapStruct
├── entity/        Entidades JPA
├── enums/         Enumerações de domínio
├── exception/     Exceções e handler global de erros
├── security/      JWT, autorização e limites de acesso
├── repository/    Repositórios Spring Data
└── service/       Regras de negócio
```

Entidades principais: `Evento`, `Convidado`, `Fornecedor`, `ItemEvento`, `ListaConvidado`
e as tabelas de auditoria `*_aud` + `revinfo`.

## Requisitos

- JDK 17+
- Maven Wrapper incluído em `EventAPI/`
- Docker e Docker Compose (opcional, para execução em container)
- PostgreSQL 16 (opcional, se rodar localmente sem Docker)

## Como executar

### 1. Com Docker Compose (recomendado)

O Compose usa o perfil de desenvolvimento e publica a API em `127.0.0.1`.
Crie um arquivo `.env` se ainda não existir. Preencha `DB_PASSWORD` com uma senha exclusiva e
`JWT_SECRET` com o resultado de `openssl rand -base64 32`. Não versione o arquivo.

```bash
test -e .env || cp .env.example .env
# Preencha as duas variáveis antes de subir os serviços.
docker compose up --build
```

A API fica disponível em `http://localhost:8080`.

### 2. Localmente

Com PostgreSQL disponível em `localhost:5432`, banco `eventapi` e usuário `postgres`,
informe a senha no terminal Bash. O Spring não carrega o arquivo `.env` do Compose automaticamente.

```bash
read -rs -p 'Senha do PostgreSQL: ' DB_PASSWORD
export DB_PASSWORD
export JWT_SECRET="$(openssl rand -base64 32)"  # chave temporária para desenvolvimento
cd EventAPI
./mvnw spring-boot:run
```

Se já existe um volume do PostgreSQL, use a senha cadastrada nele.
Editar o `.env` não altera a senha de um banco inicializado.

## Configuração

| Propriedade | Variável de ambiente | Padrão |
| --- | --- | --- |
| Profile ativo | `SPRING_PROFILES_ACTIVE` | `dev` |
| URL do banco | `DB_URL` | `jdbc:postgresql://localhost:5432/eventapi` |
| Usuário do banco | `DB_USERNAME` | `postgres` |
| Chave JWT | `JWT_SECRET` | Obrigatória |
| Senha do banco | `DB_PASSWORD` | Obrigatória |

Profiles:

- `dev`: escuta apenas em `127.0.0.1` por padrão.
- `prod`: exige as variáveis de ambiente `DB_URL`, `DB_USERNAME` e `DB_PASSWORD`, além das chaves JWT e TLS descritas abaixo.
- `test`: usado pelos testes com Testcontainers.

O schema é gerenciado exclusivamente pelo **Flyway** (`ddl-auto=validate`), com
`baseline-on-migrate` habilitado para bancos já existentes.

## Autenticação e autorização

`POST /api/auth/register` recebe JSON com `nome`, `email` e `password` (mínimo de 12 caracteres e máximo de 72 bytes UTF-8). Um cadastro válido retorna 202 também para e-mail já cadastrado. O perfil inicial é sempre `USER`. A API não verifica a titularidade da caixa de e-mail.

Envie `email` e `password` para `POST /api/auth/login`. Para `ADMIN`, inclua também um `adminCode` de uso único guardado separadamente da senha. A resposta contém `accessToken`, `refreshToken` e `expiresIn` em segundos. Envie o JWT em `Authorization: Bearer <accessToken>`. No Swagger de desenvolvimento, use **Authorize**. Não use cookies de autenticação. O servidor não libera acesso entre origens distintas por padrão.

| Método e rota | Dados e comportamento |
| --- | --- |
| POST `/api/auth/refresh` | JSON com `refreshToken`. Substitui o par de tokens e invalida o anterior. |
| POST `/api/auth/logout` | Bearer válido. Revoga a sessão atual. |
| GET `/api/auth/me` | Retorna o perfil autenticado. |
| PATCH `/api/auth/password` | Bearer e JSON com `currentPassword` e `password`. Revoga todas as sessões e códigos. |
| POST `/api/auth/reset` | JSON com `token` de recuperação e nova `password`. Revoga todas as sessões e códigos. |
| GET `/api/users` | Administrador. Lista perfis paginados. |
| PATCH `/api/users/{id}` | Administrador. JSON com `ativo` booleano para contas USER. Desativar revoga o acesso. |

O JWT dura 15 minutos. A renovação usa um segredo aleatório válido por sete dias, com prazo reiniciado a cada rotação. O banco guarda apenas o hash do segredo. Cada requisição autenticada verifica a sessão, o perfil e a conta ativa. O login aceita até 10 tentativas por e-mail e 60 por IP em 10 minutos, incluindo sucessos. Atrás de proxy, configure o limite de borda e considere que o IP observado pode ser compartilhado.

O proprietário vem do token, inclusive em lote. Apenas o proprietário e administradores acessam o evento, seus dependentes e seu histórico, inclusive após exclusão. Acesso cruzado retorna 404. Credenciais inválidas retornam 401, operações administrativas indevidas retornam 403 e excesso de tentativas retorna 429.

### Operação restrita

Use `psql` a partir de `EventAPI/` em um terminal privado, com conexão protegida e banco de destino conferido. Os comandos abaixo alteram permissões ou emitem segredos. Verifique a identidade por canal independente e confira o ID numérico antes de executar. Nunca confie apenas no e-mail informado no cadastro.

- Para provisionar o primeiro administrador, cadastre a conta, confira seu ID em `/api/auth/me` e execute `psql -v user_id=ID -f ops/admin-codes.sql`. O script promove a conta, encerra sessões e substitui códigos anteriores por dez códigos descartáveis válidos por 30 dias. Repita para reemitir após esgotamento ou troca de senha.
- Para recuperar uma conta USER, execute `psql -v user_id=ID -f ops/reset-code.sql`. Entregue o código de uso único ao titular verificado. Ele expira em 15 minutos. Não registre a saída em logs. A recuperação de administrador exige intervenção do operador de banco.
- Para produção, forneça um certificado confiável PKCS12 em `TLS_KEY_STORE` (URI `file:`) e a senha em `TLS_KEY_STORE_PASSWORD`. Use HTTPS e uma URL PostgreSQL com verificação de certificado para conexões remotas. O perfil `prod` desativa Swagger e OpenAPI.
- Injete uma chave JWT aleatória de 32 bytes em Base64 pelo gerenciador de segredos. Para rotacionar, revogue as sessões e substitua a chave em todas as instâncias de forma coordenada. A troca isolada da chave não revoga os refresh tokens.
- A limpeza horária remove sessões, códigos e contadores expirados. Eventos e revisões permanecem no banco. Defina a política de retenção e o atendimento a pedidos de exclusão antes de tratar dados reais.

## Documentação da API

Com a aplicação rodando no perfil de desenvolvimento:

- Swagger UI: `http://localhost:8080/swagger-ui.html`
- OpenAPI JSON: `http://localhost:8080/v3/api-docs`

### Endpoints

**Eventos**

| Método | Rota | Descrição |
| --- | --- | --- |
| GET | `/api/events` | Lista eventos (paginado) |
| GET | `/api/events/{id}` | Busca evento por ID |
| POST | `/api/events` | Cria evento |
| POST | `/api/events/lote` | Cria de 1 a 100 eventos por lote |
| PUT | `/api/events/{id}` | Atualiza evento |
| DELETE | `/api/events/{id}` | Remove evento |

**Histórico (auditoria)**

| Método | Rota | Descrição |
| --- | --- | --- |
| GET | `/api/events/{id}/historico` | Lista revisões do evento |
| GET | `/api/events/{id}/historico/periodo?inicio=&fim=` | Revisões em um período |
| GET | `/api/events/{id}/historico/{revisao}` | Busca uma revisão específica |

O filtro por período exige timestamps ISO 8601 com offset explícito, por exemplo
`inicio=2026-10-20T09:00:00-03:00&fim=2026-10-20T18:00:00-03:00`. O histórico permanece
consultável após a exclusão do evento e identifica operações de criação, alteração e exclusão.
O endpoint apresenta revisões da entidade evento; alterações em convidados, fornecedores e itens
não são consolidadas nessa resposta.

As datas de início e fim do evento devem estar em ordem cronológica. Na criação, título, descrição,
datas e status são obrigatórios; o título aceita até 120 caracteres. Atualizações aceitam campos
parciais: propriedades omitidas ou enviadas como `null` são mantidas sem alteração. Campos de texto
enviados com valor em branco são rejeitados.

**Sub-recursos do evento** (mesmo padrão de listagem, busca, criação, atualização e remoção):

- `/api/events/{eventoId}/convidados`
- `/api/events/{eventoId}/fornecedores`
- `/api/events/{eventoId}/itens`

As listagens retornam até 50 registros por página (padrão de 50). Use `page` e `size`.
O histórico segue a ordem decrescente das revisões. As demais listagens aceitam `sort`.

Valores de itens e contratos aceitam até 36 dígitos inteiros e duas casas decimais.
A API rejeita precisão excedente com HTTP 400 para evitar arredondamento pelo banco.

### Exemplos

Após o login, defina `TOKEN` com o access token em seu terminal privado. Para criar um evento:

```bash
curl -H "Authorization: Bearer $TOKEN" -X POST http://localhost:8080/api/events \
  -H "Content-Type: application/json" \
  -d '{
    "titulo": "Conferência de Tecnologia",
    "descricaoEvento": "Evento anual da empresa",
    "previsaoInicio": "2026-08-01T09:00:00",
    "previsaoFim": "2026-08-03T18:00:00",
    "status": "AGENDADO",
    "endereco": {
      "uf": "SP",
      "cidade": "São Paulo",
      "rua": "Av. Paulista",
      "numero": "1000",
      "cep": "01310-100"
    }
  }'
```

Adicionar um convidado ao evento `1`:

```bash
curl -H "Authorization: Bearer $TOKEN" -X POST http://localhost:8080/api/events/1/convidados \
  -H "Content-Type: application/json" \
  -d '{"nome": "Maria Silva", "email": "maria@example.com", "telefone": "11999999999", "confirmado": true}'
```

Consultar o histórico do evento `1`:

```bash
curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/events/1/historico
```

## Tratamento de erros

O `EventGlobalExceptionHandler` padroniza as respostas de erro:

| Status | Situação |
| --- | --- |
| `400 Bad Request` | Dados inválidos (Bean Validation) ou período de datas inconsistente |
| `404 Not Found` | Recurso não encontrado |
| `409 Conflict` | Violação de integridade, dependências que impedem exclusão ou conflito de atualização concorrente |

Eventos com convidados, fornecedores ou itens vinculados não podem ser excluídos; remova os
dependentes antes. Atualizações concorrentes do mesmo evento também retornam `409`; nesse caso,
recarregue os dados e tente novamente.

## Banco de dados e migrations

As migrations ficam em `EventAPI/src/main/resources/db/migration`:

- `V1__init_schema.sql` — schema inicial.
- `V2__add_version_and_audit_columns.sql` — colunas de lock otimista e auditoria de usuário.
- `V3__add_envers_validity_columns.sql` — colunas de validade exigidas pelo `ValidityAuditStrategy`.

- `V4__create_users_table.sql` — contas, sessões, códigos e limites de acesso.
- `V5__add_event_owner.sql` — coloca eventos e revisões anteriores na conta técnica bloqueada de ID 0.
- `V6__enforce_event_ownership.sql` — torna o proprietário obrigatório.

Antes de migrar uma base existente, valide backup e restauração e suspenda escritas durante a migração.
O legado fica restrito a administradores. Atribua a propriedade apenas com comprovação, em migração
revisada que mantenha o mesmo proprietário para o evento e todas as suas revisões.

A auditoria usa a estratégia de validade (`revend`/`revend_tstmp`). O listener `RevisaoListener`
registra o principal HTTP quando disponível e usa `system` em operações sem usuário autenticado.

## Testes

Os testes de integração sobem um PostgreSQL real via **Testcontainers**, portanto é
necessário ter o **Docker** em execução.

```bash
cd EventAPI
./mvnw test      # apenas testes
./mvnw verify    # testes + empacotamento
```

## Build e Docker

Build da imagem (multi-stage, runtime non-root):

```bash
cd EventAPI
docker build -t evento-api .
```

O Dockerfile usa `maven:3.9-eclipse-temurin-17` no estágio de build e
`eclipse-temurin:17-jre` em runtime, executando a aplicação com usuário não privilegiado.

## CI

O workflow em `.github/workflows/ci.yml` roda `bash mvnw -B verify` a cada push na `main` e
em pull requests.
