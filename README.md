<p align="center">
  <img alt="Logo do NewsTrust" src="docs/newstrust-logo.png" width="160" />
</p>

<h1 align="center">NewsTrust — Backend</h1>

<p align="center"><strong>Combate à desinformação com transparência, evidências e alfabetização midiática</strong></p>

<p align="center">Motor explicável de análise de credibilidade de notícias, fontes, links, prints e áudios — sem caixa-preta e sem ditar verdades absolutas.</p>

<p align="center">
  <img alt="Java 25" src="https://img.shields.io/badge/Java-25-0A1F3D?style=flat-square&logo=openjdk&logoColor=white" />
  <img alt="Spring Boot 3.4" src="https://img.shields.io/badge/Spring_Boot-3.4-0A1F3D?style=flat-square&logo=springboot&logoColor=white" />
  <img alt="PostgreSQL + pgvector" src="https://img.shields.io/badge/PostgreSQL-pgvector-0A1F3D?style=flat-square&logo=postgresql&logoColor=white" />
  <img alt="LangChain4j" src="https://img.shields.io/badge/LangChain4j-Gemini_%7C_OpenAI-0A1F3D?style=flat-square" />
  <img alt="Flyway" src="https://img.shields.io/badge/Flyway-migrations-0A1F3D?style=flat-square&logo=flyway&logoColor=white" />
  <img alt="ArchUnit" src="https://img.shields.io/badge/ArchUnit-hexagonal-0A1F3D?style=flat-square" />
  <img alt="OpenAPI" src="https://img.shields.io/badge/OpenAPI-Swagger_UI-0A1F3D?style=flat-square&logo=swagger&logoColor=white" />
</p>

<p align="center">
  <a href="https://github.com/jvpgjava/NewsTrust-frontend-v2"><img alt="Frontend web" src="https://img.shields.io/badge/Frontend_web-Angular_22-38BDF8?style=flat-square&logo=github&logoColor=white" /></a>
</p>

## Sobre

A desinformação circula rápido demais para ser enfrentada apenas com rótulos opacos de "verdadeiro" ou "falso". Quando uma ferramenta entrega apenas um veredito sem mostrar o porquê, o leitor não aprende a investigar por conta própria — e confia cegamente ou desconfia de tudo.

O **NewsTrust** nasceu com outro propósito: unir análise computacional determinística, verificação cruzada em fontes jornalísticas e agências de checagem (rede brasileira e global IFCN), leitura lateral e teoria da inoculação psicológica em uma plataforma aberta de apoio ao pensamento crítico e à alfabetização midiática, fundamentada no artigo apresentado no **InovaEduBr Summit 2026**.

Este repositório abriga o **backend** da plataforma em Java 25 e Spring Boot 3.4 com Arquitetura Hexagonal estrita. A experiência visual — análise por texto, link, imagem e áudio, comparador lado a lado, modo sala de aula, grafo interativo de confiança e painel de observabilidade — vive no [frontend web](https://github.com/jvpgjava/NewsTrust-frontend-v2).

## Modelo de pontuação

O score final de credibilidade (`0` a `100`) nunca é inventado por um LLM: ele é sempre calculado por uma fórmula linear determinística em Java puro (`CredibilityScoreCalculator`), com faixas claras de apoio à decisão (**Baixo Risco** `>= 70`, **Atenção** `40–69,9`, **Alto Risco** `< 40`) e margem de incerteza explícita:

```text
S = (wR × R) + (wT × T) + (wV × V) + (wD × D)
```

- **R — Reputação da fonte (`0,35` padrão):** combina ScamAdviser, lista curada de veículos jornalísticos e agências de checagem brasileiras e internacionais (IFCN) com suporte a subdomínios, registro de portais de sátira, consulta gratuita de idade do domínio via **RDAP** (`rdap.registro.br` / `rdap.org`) e heurísticas contra imitação de marca (*typosquatting*) e TLDs de alto risco.
- **T — Consistência textual (`0,25` padrão):** aplica heurísticas da teoria da inoculação em **PT / EN / ES** (falsa urgência, linguagem alarmista, conspiração, clickbait, falsa dicotomia, atribuição vaga), preserva siglas jornalísticas reais (IBGE, STF, ANVISA, OMS), distingue relato factual de opinião e sátira, marca trechos suspeitos no texto original (XAI inline) e combina com análise semântica estruturada em JSON via LLM (`temperature = 0.0`).
- **V — Verificação cruzada (`0,30` padrão):** realiza **busca híbrida no RAG** (75% similaridade semântica `pgvector` HNSW + 25% busca lexical `tsvector` GIN) com corte mínimo de similaridade e proteção anti-autovazamento, somada à verificação externa via **Google Fact Check Tools API**, allowlist de veículos e checadores globais (Aos Fatos, Lupa, Comprova, Boatos.org, E-Farsas, AFP Checamos, Maldita.es, Chequeado, Newtral, Snopes, PolitiFact, Full Fact) e classificação de *stance* (`DEBUNKS`, `CONTRADICTS`, `CONFIRMS`, `INCONCLUSIVE`) com dominância de desmentidos.
- **D — Padrão de disseminação (`0,10` padrão):** detecta marcadores textuais de corrente viral e **surto real de repetições nas últimas 24 horas** no histórico vetorial (`pgvector`), aplicando baseline neutro transparente (`50/100`) quando não há sinais de propagação.

Os pesos são selecionáveis por perfil de domínio sem recompilar código — **Padrão** (`0.35 / 0.25 / 0.30 / 0.10`), **Eleitoral** (`0.20 / 0.20 / 0.50 / 0.10`) e **Saúde Pública** (`0.50 / 0.20 / 0.20 / 0.10`) — além de incluir um calibrador estatístico de pesos por grid-search (`WeightCalibrationService`).

## Funcionalidades

- **Análise multimodal completa** — verificação de notícias por **texto**, **URL de artigo** (extrator HTML protegido contra SSRF e DNS rebinding), **print/imagem** (extração visual + inspeção de procedência **C2PA Content Credentials** e metadados EXIF/XMP de geradores de IA como Midjourney, DALL-E, Stable Diffusion, Firefly e SynthID) e **áudio encaminhado** (`.ogg`, `.mp3`, `.m4a`, `.wav`).
- **Alegações atômicas e explicabilidade (XAI)** — decompõe textos complexos em afirmações individuais verificáveis (para detectar meias-verdades), destaca inline os gatilhos manipulativos no texto submetido, alerta sobre **anacronismo temporal** (conteúdo antigo reciclado como atual), calcula margem de incerteza e score recalibrado, e gera passos práticos de **leitura lateral**.
- **Comparador lado a lado e avaliação em lote** — compara duas versões de uma pauta fator por fator (`ΔR`, `ΔT`, `ΔV`, `ΔD`) e avalia conjuntos rotulados em lote com matriz de confusão, precisão, recall e Macro F1.
- **Estudo piloto e uso em sala de aula** — registra pré-julgamentos humanos independentes antes do score do sistema, permite contestação pedagógica fundamentada, calcula **Kappa de Cohen** (matriz 3×3) e exporta CSV protegido contra formula injection.
- **Ingestor RSS oficial e busca híbrida** — sincroniza sob demanda (`POST /api/feeds/sync`) ou por agendamento (`TrustedFeedsScheduler`) reportagens e checagens oficiais com parser XML endurecido contra XXE.
- **Rede de confiança em tempo real** — expõe grafos prontos para D3.js (rede de fontes e rede semântica de notícias via HNSW) e transmite atualizações instantâneas via **Server-Sent Events (SSE)**.
- **Provedor de IA flexível** — suporta **Google Gemini** e qualquer API **OpenAI-compatible** (`OpenAiCompatibleChatModel`), além de embeddings locais determinísticos de 768 dimensões (`LocalFeatureHashingEmbeddingModel`), permitindo rodar o sistema completo com `pgvector` em diferentes provedores sem alterar o domínio.
- **Observabilidade e telemetria de guardrails** — endpoint `GET /api/metrics/observability` com distribuição de risco, detecções de *prompt injection*, acionamentos da guarda de saída, latências médias por estágio e métricas do estudo piloto.

## Arquitetura

O sistema segue **Arquitetura Hexagonal (Ports & Adapters)** validada continuamente por testes automatizados com **ArchUnit** (`HexagonalArchitectureTest`): o núcleo em `domain` é Java puro, sem qualquer dependência de Spring, JPA, Jackson ou LangChain4j; `application` orquestra os casos de uso em paralelo com **Virtual Threads (Project Loom)**; e `infrastructure` concentra adaptadores REST, persistência JPA/`pgvector`, provedores de IA, busca externa, RDAP, RSS e filtros de segurança.

```mermaid
flowchart TD
  FE[Frontend Angular 22] --> API[REST Controllers + SSE + Guard Filters]
  API --> APP[Application Services / Virtual Threads]
  APP --> DOM[Domain Core — Score R/T/V/D, Guardrails, XAI, Kappa]
  APP --> PG[(PostgreSQL + pgvector + tsvector)]
  APP --> LLM[LLM Provider — Gemini ou OpenAI-compatible]
  APP --> EXT[Fact Check API + Allowlist IFCN + Stance]
  APP --> REP[ScamAdviser + Curadoria + RDAP]
  SCHED[RSS Scheduler / Sync] --> PG
```

## Endpoints principais

| Método | Rota | Descrição |
|---|---|---|
| `POST` | `/api/analysis/content` | Analisa título, texto, URL opcional e perfil de pesos |
| `GET` | `/api/analysis/content` | Lista e filtra o histórico de análises |
| `GET` | `/api/analysis/content/{id}` | Recupera uma análise específica (link compartilhável) |
| `POST` | `/api/analysis/url` | Extrai artigo de uma URL (anti-SSRF) e executa o pipeline completo |
| `POST` | `/api/analysis/image` | Analisa print/imagem com inspeção C2PA/EXIF + OCR multimodal |
| `POST` | `/api/analysis/audio` | Transcreve e verifica áudios encaminhados (`.ogg`, `.mp3`, `.m4a`, `.wav`) |
| `POST` | `/api/analysis/compare` | Compara duas notícias lado a lado com deltas de R, T, V e D |
| `POST` | `/api/analysis/batch` | Avalia lote de notícias com matriz de confusão, precisão, recall e Macro F1 |
| `GET` | `/api/analysis/profiles` | Lista os perfis de pesos configurados (`default`, `election`, `public-health`) |
| `POST` | `/api/analysis/source` | Avalia a credibilidade de uma fonte/domínio isolado |
| `GET` | `/api/graph/sources` | Grafo da rede de fontes (`nodes` e `edges`) |
| `GET` | `/api/graph/news` | Grafo semântico da rede de notícias via `pgvector` HNSW |
| `GET` | `/api/graph/news/{id}` | Detalhes e vizinhos mais próximos de um nó do grafo |
| `GET` | `/api/events/analyses` | Stream SSE com atualizações em tempo real |
| `POST` | `/api/pilot/assessments` | Registra avaliação humana do estudo piloto / sala de aula |
| `PATCH` | `/api/pilot/assessments/{id}/contest` | Registra contestação pedagógica fundamentada |
| `GET` | `/api/pilot/metrics` | Métricas de concordância e **Kappa de Cohen** |
| `GET` | `/api/pilot/export.csv` | Exportação CSV segura (anti formula injection) |
| `POST` | `/api/feeds/sync` | Sincroniza feeds RSS oficiais na base RAG (protegível por `X-Admin-Key`) |
| `GET` | `/api/metrics/observability` | Telemetria de guardrails, latências, provedor ativo e piloto |

Documentação interativa disponível em `http://localhost:8080/swagger-ui.html` quando executando em perfil `dev`. Todos os erros seguem o padrão **Problem Details (RFC 7807)**.

## Como rodar

### Pré-requisitos

- **JDK 25**
- **PostgreSQL 16+** com a extensão [pgvector](https://github.com/pgvector/pgvector) instalada
- Não é necessário instalar Maven globalmente — o repositório inclui o Maven Wrapper (`./mvnw` / `mvnw.cmd`)

### 1. Preparar o banco de dados

```sql
CREATE DATABASE newstrust;
\c newstrust
CREATE EXTENSION IF NOT EXISTS vector;
```

As migrações (`V1` a `V4`) são aplicadas automaticamente pelo **Flyway** na inicialização.

### 2. Configurar variáveis de ambiente

Nenhum segredo fica no repositório. Veja [application-example.properties](application-example.properties) para referência completa. As principais variáveis são:

| Variável | Para quê |
|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | Conexão com o PostgreSQL + `pgvector` |
| `NEWSTRUST_AI_PROVIDER` | Provedor de chat: `gemini` (padrão) ou `openai-compatible` |
| `NEWSTRUST_AI_EMBEDDING_PROVIDER` | Embeddings 768D: `auto`, `gemini` ou `local` |
| `GEMINI_API_KEY_DEV` / `GEMINI_API_KEY_PROD` | Chave da API Google Gemini (quando `provider=gemini`) |
| `NEWSTRUST_AI_OPENAI_BASE_URL`, `NEWSTRUST_AI_OPENAI_API_KEY`, `NEWSTRUST_AI_OPENAI_CHAT_MODEL` | Configuração para APIs OpenAI-compatible |
| `SCAMADVISER_API_KEY` | Opcional — enriquece o Fator R com consultas ao ScamAdviser |
| `GOOGLE_FACTCHECK_API_KEY` | Opcional — consulta oficial de *ClaimReview* no Google Fact Check Tools |
| `NEWSTRUST_ADMIN_API_KEY` | Opcional — exige cabeçalho `X-Admin-Key` em `POST /api/feeds/sync` (e export CSV) |

### 3. Executar localmente

```powershell
# Exemplo usando Google Gemini
$env:DB_URL = "jdbc:postgresql://localhost:5432/newstrust"
$env:DB_USERNAME = "postgres"
$env:DB_PASSWORD = "sua-senha"
$env:GEMINI_API_KEY_DEV = "sua-chave-gemini"

.\mvnw.cmd spring-boot:run
```

A API sobe em `http://localhost:8080` com Swagger UI em `http://localhost:8080/swagger-ui.html`.

## Testes

```powershell
.\mvnw.cmd test
```

A suíte conta com **110 testes automatizados** sem dependência de serviços externos, cobrindo:
- Regras puras de domínio (cálculo determinístico R/T/V/D, verificação cruzada, anacronismo, incerteza, C2PA, detecção de idioma e calibração de pesos);
- **ArchUnit** (`HexagonalArchitectureTest`) garantindo o isolamento das camadas hexagonais;
- Regressão de segurança e guardrails (`GuardrailsTest` — *prompt injection*, ofuscação zero-width, SSRF, vazamento interno e contradição de score);
- Benchmark reproduzível com matriz de confusão, precisão, recall e Macro F1 (`GoldenEvaluationBenchmarkTest`).

## Estrutura do repositório

```text
.
├── src/main/java/com/newstrust/
│   ├── domain/             # Java puro: modelos, cálculo R/T/V/D, guardrails, XAI, C2PA, calibração e ports
│   ├── application/        # Casos de uso (análise, multimodal, comparador, lote, piloto, RSS, observabilidade)
│   └── infrastructure/
│       ├── adapter/in/     # Controllers REST, OpenAPI, filtros de segurança (Rate Limit / Admin Key), SSE e Scheduler
│       ├── adapter/out/    # JPA + pgvector, Gemini/OpenAI-compatible, RDAP, ScamAdviser, Fact Check, Allowlist e RSS
│       └── config/         # CORS, OpenAPI, perfis de pontuação e beans de domínio
├── src/main/resources/
│   ├── db/migration/       # Migrações versionadas do Flyway (V1–V4)
│   └── reputation/         # Listas curadas de veículos, agências IFCN e portais de sátira
├── src/test/java/          # 110 testes (unitários, ArchUnit, guardrails, benchmark e v3)
└── docs/                   # Identidade visual
```

## Segurança e guardrails

Segurança e confiabilidade epistêmica fazem parte do pipeline em todas as camadas:

- **Input Guard (`InputGuard` / `SafeText`):** remove caracteres de controle e ofuscação *zero-width*, detecta tentativas de *prompt injection*, isola todo texto externo em delimitadores de dados (`<<NEWS_DATA>>`, `<<EXTERNAL_EVIDENCE>>`) e valida URLs contra SSRF e DNS rebinding.
- **Output Guard (`ExplanationOutputGuard`):** inspeciona toda saída gerada por LLM antes de responder ou persistir — impede vazamento de termos internos (RAG, embeddings, prompt), bloqueia URLs inventadas, rejeita contradições com o score determinístico e veta afirmações absolutistas sobre a verdade, acionando fallback pedagógico determinístico quando necessário.
- **Proteção de borda:** `RateLimitingFilter` por janela deslizante por IP (`429 Too Many Requests`), `AdminApiKeyFilter` em tempo constante (`X-Admin-Key`), parser XML de RSS endurecido contra XXE e exportação CSV protegida contra *formula injection*.

## Contribuindo

Contribuições são muito bem-vindas — seja com novas heurísticas de alfabetização midiática, fontes IFCN, testes ou melhorias de engenharia:

1. Faça um fork e crie sua branch a partir da `master`.
2. Execute `.\mvnw.cmd test` antes e depois das alterações.
3. Preserve as fronteiras hexagonais: regras de negócio em `domain` sem dependência de framework e integrações atrás de ports.
4. Nunca commite segredos, arquivos `.env` ou `application-dev.properties`.
5. Abra um Pull Request descrevendo o contexto e os testes adicionados.
