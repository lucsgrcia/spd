# Integração de camadas de persistência ORM × ODM com Apache Camel

Exemplo de integração entre duas camadas de persistência distintas, uma **relacional (ORM)** e outra **documental (ODM)**, mantidas sincronizadas por um **integrador construído com Apache Camel**. A comunicação entre eles usa padrões de integração: canal Pub/Sub, rotas, processadores, tradutores e **modelo canônico de dados**.

Trabalho baseado nos tutoriais [Integrador Redis I](https://github.com/marceloakira/tutorials/tree/main/integrador-redis) e [Integrador Redis II](https://github.com/marceloakira/tutorials/tree/main/integrador-redis2). Esses tutoriais implementam apenas `CREATE` em um sentido e deixam como exercício UPDATE/DELETE e a sincronização no sentido inverso. Este projeto implementa **sincronização bidirecional de CREATE, UPDATE e DELETE**, com tolerância a falhas.

---

## Sumário

1. [Introdução](#1-introdução)
2. [Conceitos e padrões de integração](#2-conceitos-e-padrões-de-integração)
3. [Arquitetura](#3-arquitetura)
4. [Modelagem](#4-modelagem)
5. [Estrutura do projeto](#5-estrutura-do-projeto)
6. [Compilação](#6-compilação)
7. [Execução](#7-execução)
8. [Testes](#8-testes)
9. [Exemplos de execução bem-sucedida](#9-exemplos-de-execução-bem-sucedida)
10. [Decisões de projeto, limitações e trabalhos futuros](#10-decisões-de-projeto-limitações-e-trabalhos-futuros)
11. [Referências](#11-referências)

---

## 1. Introdução

### 1.1 Cenário

Uma empresa usa dois sistemas que cadastram **a mesma pessoa**, cada um com sua tecnologia de persistência e suas próprias convenções:

| | **Módulo 1: Sistema de Vendas** | **Módulo 2: Sistema de CRM** |
|---|---|---|
| Paradigma | Relacional | Documental |
| Mapeamento | **ORM**: ORMLite | **ODM**: Morphia |
| Banco | SQLite (`dados/vendas.db`) | MongoDB (banco `crm`, coleção `contatos`) |
| Entidade compartilhada | `Cliente` (tabela `clientes`) | `Contato` (documento) |
| Dados exclusivos | `Pedido` (tabela `pedidos`, N:1 com cliente) | histórico de `interacoes`, e-mails/telefones secundários |

Quando um cliente é criado, alterado ou excluído em um sistema, a mudança precisa aparecer no outro **sem que um sistema conheça o modelo de dados do outro**.

### 1.2 Objetivos

- Manter dois modelos heterogêneos sincronizados **nos dois sentidos** (Vendas → CRM e CRM → Vendas).
- Desacoplar os sistemas com um **canal de eventos Pub/Sub** (Redis).
- Concentrar a lógica de integração em um **integrador com Apache Camel**, organizado em rotas e processadores.
- Usar um **Modelo de Dados Canônico** como intermediário entre os modelos.
- Tratar os problemas práticos: mensagens duplicadas, mensagens inválidas, falhas temporárias do destino, eco (loop infinito) e registros cadastrados antes da integração existir.

---

## 2. Conceitos e padrões de integração

### 2.1 ORM × ODM

- **ORM (Object-Relational Mapping)** mapeia objetos para **tabelas e linhas**. Relacionamentos viram chaves estrangeiras (`Pedido.cliente_id`). Aqui é usado o **ORMLite** com anotações `@DatabaseTable`/`@DatabaseField`.
- **ODM (Object-Document Mapping)** mapeia objetos para **documentos** (JSON/BSON). Relacionamentos "parte-todo" viram **subdocumentos embutidos** e listas viram **arrays** (`nome: {primeiro, sobrenome}`, `emails: [...]`). Aqui é usado o **Morphia** com `@Entity`/`@Id`.

A diferença vai além da tecnologia: a mesma informação tem **forma** diferente em cada sistema (nome inteiro × nome separado, CPF com máscara × só dígitos, `dd/MM/aaaa` × ISO-8601, um telefone × lista de telefones). Resolver isso é o papel dos **tradutores** e do **modelo canônico**.

### 2.2 Padrões de integração (EIP) utilizados

Catálogo de Hohpe e Woolf, *Enterprise Integration Patterns* (2004). A tabela mostra onde cada padrão está no código:

| Padrão (EIP) | Onde | O que faz aqui |
|---|---|---|
| **Event Message** | [`EventoCrud`](comum/src/main/java/br/ufg/inf/comum/EventoCrud.java) | Envelope publicado após cada escrita (`origem`, `entidade`, `operacao`, `idOrigem`, `dados`, `idEvento`). |
| **Publish-Subscribe Channel** | Redis, canal `crud-eventos` ([`PublicadorRedis`](comum/src/main/java/br/ufg/inf/comum/PublicadorRedis.java)) | Os sistemas publicam sem saber quem consome. |
| **Event-Driven Consumer** | [`AssinanteRedis`](integrador/src/main/java/br/ufg/inf/integrador/redis/AssinanteRedis.java) + rota `entrada-redis` | O integrador reage a cada mensagem que chega (Lettuce → `ProducerTemplate` → `seda:`). |
| **Message Channel** (interno) | `seda:eventos-recebidos`, `direct:*` | Canais internos do Camel que ligam as rotas. |
| **Message Filter** | rota `recepcao` | Descarta entidades que não fazem parte do modelo canônico (ex.: `Pedido`). |
| **Idempotent Receiver** | rota `receptor-idempotente` | Ignora eventos já processados (mesmo `idEvento`). |
| **Content-Based Router** | rota `roteador-por-conteudo` e escolha *DELETE × upsert* | Encaminha pelo cabeçalho `origem` e depois pela `operacao`. |
| **Message Translator** | pacote [`tradutores`](integrador/src/main/java/br/ufg/inf/integrador/tradutores) | 4 tradutores: Vendas→Canônico, CRM→Canônico, Canônico→Vendas, Canônico→CRM. |
| **Canonical Data Model** | [`ClienteCanonico`](integrador/src/main/java/br/ufg/inf/integrador/canonico/ClienteCanonico.java) + [`MapeamentoId`](integrador/src/main/java/br/ufg/inf/integrador/canonico/MapeamentoId.java) | Representação neutra + correspondência de identificadores entre sistemas. |
| **Channel Adapter** | [`AdaptadorVendas`](integrador/src/main/java/br/ufg/inf/integrador/adaptadores/AdaptadorVendas.java), [`AdaptadorCrm`](integrador/src/main/java/br/ufg/inf/integrador/adaptadores/AdaptadorCrm.java) | Transforma a mensagem em operação na camada de persistência do destino. |
| **Dead Letter Channel** | `errorHandler(deadLetterChannel(...))` + rota `dead-letter-channel` | Após 3 reentregas com *back-off* exponencial, a mensagem original vai para a lista Redis `crud-eventos:dlq`. |
| **Invalid Message Channel** | `onException(DadosInvalidosException)` | Mensagem malformada (JSON quebrado, CPF inválido) vai direto para a DLQ, sem reentrega. |

### 2.3 Por que um modelo canônico?

Sem modelo canônico, cada par de sistemas precisa de um tradutor direto. Com *n* sistemas são até *n(n−1)* tradutores. Com o modelo canônico, cada sistema precisa apenas de **2 tradutores** (nativo → canônico e canônico → nativo). Um terceiro sistema entraria com 2 tradutores novos, sem tocar nos existentes.

O canônico usa **formatos abertos e sem ambiguidade**: UUID, CPF só com dígitos, data ISO-8601, telefone E.164 e e-mail em minúsculas.

---

## 3. Arquitetura

### 3.1 Visão de componentes

```mermaid
flowchart LR
    subgraph M1["Módulo 1 - Sistema de Vendas (ORM)"]
        VA["VendasApp (CLI)"] --> RV["Repositorio genérico<br/>ORMLite"]
        RV --> SQL[("SQLite<br/>vendas.db")]
    end

    subgraph M2["Módulo 2 - Sistema de CRM (ODM)"]
        CA["CrmApp (CLI)"] --> RC["RepositorioContatos<br/>Morphia"]
        RC --> MDB[("MongoDB<br/>crm.contatos")]
    end

    RV -- "PUBLISH EventoCrud" --> CH{{"Redis Pub/Sub<br/>canal crud-eventos"}}
    RC -- "PUBLISH EventoCrud" --> CH

    subgraph M3["Módulo 3 - Integrador (Apache Camel)"]
        AS["AssinanteRedis<br/>(Lettuce)"] --> RT["Rotas Camel<br/>filtro, deduplicação, roteador,<br/>tradutores, processadores"]
        RT --> AV["AdaptadorVendas"]
        RT --> AC["AdaptadorCrm"]
        RT --> CAN[("integrador.db<br/>modelo canônico +<br/>mapeamento de ids")]
        RT --> DLQ[("Redis<br/>crud-eventos:dlq")]
    end

    CH -- "SUBSCRIBE" --> AS
    AV -- "ORM, sem publicar" --> SQL
    AC -- "ODM, sem publicar" --> MDB
```

Os três módulos dependem apenas do **contrato do evento** (módulo `comum`). O Vendas não conhece o CRM e vice-versa; só o integrador conhece os dois modelos.

**Prevenção de eco:** quando o integrador grava no destino, usa a camada de persistência do próprio módulo **sem publicador** (`new SistemaVendas(arquivo, null)`). Sem isso, a gravação geraria um novo evento, que seria sincronizado de volta, indefinidamente. Há uma segunda proteção: se os dados compartilhados não mudaram, nada é gravado (`[SEM ALTERACAO]`).

### 3.2 Rotas Camel

Definidas em [`RotasIntegracao`](integrador/src/main/java/br/ufg/inf/integrador/rotas/RotasIntegracao.java) (Java DSL), num total de 11 rotas:

```mermaid
flowchart TD
    IN["entrada-redis<br/>seda:eventos-recebidos"] --> REC["recepcao<br/>DesserializadorEvento<br/>(JSON -> EventoCrud + cabeçalhos)"]
    REC -->|"entidade = Pedido etc."| FIL["FILTRADO<br/>(Message Filter)"]
    REC -->|"Cliente / Contato"| IDEM["receptor-idempotente<br/>(Idempotent Receiver)"]
    IDEM -->|"idEvento repetido"| DUP["DUPLICADO - ignorado"]
    IDEM --> ROT{"roteador-por-conteudo<br/>header origem"}
    ROT -->|VENDAS| VC{"vendas-para-crm<br/>header operacao"}
    ROT -->|CRM| CV{"crm-para-vendas<br/>header operacao"}
    VC -->|"CREATE / UPDATE"| VCU["vendas-para-crm-upsert"]
    VC -->|DELETE| VCD["vendas-para-crm-exclusao"]
    CV -->|"CREATE / UPDATE"| CVU["crm-para-vendas-upsert"]
    CV -->|DELETE| CVD["crm-para-vendas-exclusao"]

    VCU --> P1["1. TradutorVendasParaCanonico"] --> P2["2. ResolvedorCanonico<br/>(idCanonico, idDestino,<br/>houve alteração?)"]
    P2 -->|"sem alteração"| SA["SEM ALTERACAO - encerra"]
    P2 --> P3["3. TradutorCanonicoParaCrm"] --> P4["4. AdaptadorCrm<br/>(cria ou atualiza no MongoDB)"] --> P5["5. RegistradorSincronizacao<br/>(grava canônico + mapeamento)"]

    ERR["qualquer rota"] -.->|"falha técnica:<br/>3 reentregas + back-off"| DL["dead-letter-channel<br/>LPUSH crud-eventos:dlq"]
    ERR -.->|"DadosInvalidosException"| DL
```

O fluxo `crm-para-vendas-upsert` é simétrico: `TradutorCrmParaCanonico` → `ResolvedorCanonico` → `TradutorCanonicoParaVendas` → `AdaptadorVendas` → `RegistradorSincronizacao`. Os dois sentidos são gerados pelo mesmo método `configurarFluxo(origem, tradutorEntrada, tradutorSaida)`.

### 3.3 Sequência: cliente criado no Vendas

```mermaid
sequenceDiagram
    autonumber
    actor U as Usuário
    participant V as VendasApp<br/>(ORM)
    participant SQL as SQLite
    participant R as Redis<br/>crud-eventos
    participant I as Integrador<br/>(Camel)
    participant C as integrador.db<br/>(canônico)
    participant M as MongoDB<br/>(CRM)

    U->>V: criar-cliente "Maria Clara Souza" 529.982.247-25 ...
    V->>SQL: INSERT INTO clientes
    V->>R: PUBLISH EventoCrud{CREATE, Cliente#1, dados}
    R-->>I: mensagem (Event-Driven Consumer)
    I->>I: desserializa, filtra, deduplica, roteia (origem=VENDAS)
    I->>I: Vendas -> Canônico (nome separado, CPF só dígitos, data ISO, E.164)
    I->>C: busca mapeamento idVendas=1 (não existe: novo UUID)
    I->>I: Canônico -> Contato
    I->>M: sem mapeamento - busca contato pelo CPF - não existe - insert
    M-->>I: ObjectId 6b0f53...
    I->>C: grava ClienteCanonico + MapeamentoId{idVendas=1, idCrm=6b0f53...}
```

Se o destino falhar no passo 9, o Camel reentrega até 3 vezes. Persistindo a falha, a mensagem **original** vai para a DLQ e **nada é confirmado no modelo canônico**. É por isso que o passo 11 vem por último.

---

## 4. Modelagem

### 4.1 Módulo 1: modelo relacional (ORM)

```mermaid
classDiagram
    direction LR
    class Cliente {
        <<tabela clientes>>
        +Integer id  «PK autoincremento»
        +String nomeCompleto
        +String cpf  «529.982.247-25»
        +String dataNascimento  «dd/MM/aaaa»
        +String email
        +String telefone  «(62) 99876-5432»
        +boolean ativo
    }
    class Pedido {
        <<tabela pedidos>>
        +Integer id
        +Cliente cliente  «FK cliente_id»
        +String descricao
        +double valorTotal
        +String dataPedido
    }
    Cliente "1" <-- "*" Pedido
```

### 4.2 Módulo 2: modelo documental (ODM)

```mermaid
classDiagram
    direction LR
    class Contato {
        <<coleção contatos>>
        +ObjectId id
        +Nome nome  «subdocumento»
        +String documento  «52998224725, indexado»
        +LocalDate nascimento  «ISO»
        +List~String~ emails  «[0] = principal»
        +List~String~ telefones  «E.164, [0] = principal»
        +StatusContato status
        +List~Interacao~ interacoes  «subdocumentos»
    }
    class Nome {
        <<embutido>>
        +String primeiro
        +String sobrenome
    }
    class Interacao {
        <<embutido>>
        +LocalDateTime quando
        +String canal
        +String descricao
    }
    class StatusContato {
        <<enum>>
        ATIVO
        INATIVO
    }
    Contato *-- Nome
    Contato *-- "*" Interacao
    Contato --> StatusContato
```

Exemplo real de documento gravado (saída de `crm.jar mostrar-documento`):

```json
{"id":"6b0f536876bbf972849dd2bb","nome":{"primeiro":"Maria","sobrenome":"Clara Souza"},
 "documento":"52998224725","nascimento":"1990-03-15","emails":["maria.souza@exemplo.com"],
 "telefones":["+5562988881111"],"status":"ATIVO",
 "interacoes":[{"quando":"2026-12-01T20:08:41","canal":"WHATSAPP","descricao":"Pediu catálogo de notebooks"}]}
```

### 4.3 Modelo de Dados Canônico (integrador)

```mermaid
classDiagram
    direction LR
    class ClienteCanonico {
        <<tabela cliente_canonico>>
        +String idCanonico  «UUID»
        +String prenome
        +String sobrenome
        +String cpf  «11 dígitos»
        +String dataNascimento  «ISO-8601»
        +String email  «minúsculas»
        +String telefone  «E.164»
        +boolean ativo
        +String atualizadoEm
    }
    class MapeamentoId {
        <<tabela mapeamento_id>>
        +String idCanonico  «PK»
        +String idVendas  «indexado»
        +String idCrm  «indexado»
        +String ultimaAtualizacao
        +String origemUltimaAtualizacao
    }
    ClienteCanonico "1" -- "1" MapeamentoId
```

O `MapeamentoId` resolve o problema dos **identificadores heterogêneos**: inteiro autoincremento no Vendas e ObjectId no CRM. Para atualizar ou excluir no destino, o integrador precisa saber qual registro de lá corresponde ao da origem.

### 4.4 Correspondência de atributos e regras de tradução

| Vendas (`Cliente`) | Canônico (`ClienteCanonico`) | CRM (`Contato`) | Regra |
|---|---|---|---|
| `id` = `1` | `idCanonico` = UUID (+ `MapeamentoId`) | `id` = `ObjectId` | ids locais nunca são copiados, só mapeados |
| `nomeCompleto` = `"Maria Clara Souza"` | `prenome` = `"Maria"`, `sobrenome` = `"Clara Souza"` | `nome.primeiro`, `nome.sobrenome` | separa no 1º espaço / concatena |
| `cpf` = `"529.982.247-25"` | `cpf` = `"52998224725"` | `documento` = `"52998224725"` | remove/aplica máscara; exige 11 dígitos |
| `dataNascimento` = `"15/03/1990"` | `"1990-03-15"` | `nascimento` = `LocalDate` | `dd/MM/aaaa` ↔ ISO, validação estrita (31/02 é rejeitado) |
| `email` | `email` (minúsculas) | `emails[0]` | só o e-mail **principal** é compartilhado |
| `telefone` = `"(62) 99876-5432"` | `"+5562998765432"` | `telefones[0]` | nacional ↔ E.164 |
| `ativo` = `true/false` | `ativo` | `status` = `ATIVO/INATIVO` | booleano ↔ enum |
| `pedidos` | — | — | exclusivo do Vendas (preservado) |
| — | — | `interacoes`, `emails[1..]`, `telefones[1..]` | exclusivo do CRM (preservado) |

Na atualização, os adaptadores aplicam **somente os campos compartilhados** sobre o registro existente (`copiarDadosCadastrais`). Os dados exclusivos de cada sistema nunca são sobrescritos.

---

## 5. Estrutura do projeto

Projeto Maven multi-módulo, na pasta `atividade-05-integracao/` do repositório (`pom.xml` pai na raiz desta pasta):

```
atividade-05-integracao/
├── pom.xml                        # POM pai (versões, módulos)
├── docker-compose.yml             # Redis + MongoDB (opcional)
├── scripts/demo.sh                # roteiro de demonstração
├── docs/execucao/                 # saídas reais de execução e de testes
│
├── comum/                         # contrato compartilhado (não é um sistema)
│   └── br/ufg/inf/comum/          #   EventoCrud, Operacao, Sistema, PublicadorRedis, Json, Configuracao
│
├── persistencia-orm/              # MÓDULO 1 - Sistema de Vendas (ORMLite + SQLite)
│   └── br/ufg/inf/vendas/
│       ├── modelo/                #   Cliente, Pedido
│       ├── persistencia/          #   BancoDeDados, Repositorio<T,ID> (publica eventos)
│       ├── SistemaVendas.java     #   fachada da camada
│       └── VendasApp.java         #   CLI
│
├── persistencia-odm/              # MÓDULO 2 - Sistema de CRM (Morphia + MongoDB)
│   └── br/ufg/inf/crm/
│       ├── modelo/                #   Contato, Nome, Interacao, StatusContato
│       ├── persistencia/          #   ConexaoMongo, RepositorioContatos (publica eventos)
│       ├── SistemaCrm.java        #   fachada da camada
│       └── CrmApp.java            #   CLI
│
└── integrador/                    # MÓDULO 3 - Integrador (Apache Camel)
    └── br/ufg/inf/integrador/
        ├── rotas/                 #   RotasIntegracao (11 rotas), Endpoints, Cabecalhos
        ├── redis/                 #   AssinanteRedis (Event-Driven Consumer)
        ├── tradutores/            #   4 Message Translators + Normalizacao
        ├── processadores/         #   Desserializador, ResolvedorCanonico, RegistradorSincronizacao,
        │                          #   ProcessadorExclusao, ProcessadorDeadLetter
        ├── adaptadores/           #   AdaptadorVendas, AdaptadorCrm (Channel Adapters)
        ├── canonico/              #   ClienteCanonico, MapeamentoId, ArmazemCanonico
        ├── dlq/                   #   DeadLetterRedis, DeadLetterEmMemoria
        ├── Integrador.java        #   montagem dos componentes
        └── IntegradorApp.java     #   main
```

Dependências entre módulos: `comum` ← `persistencia-orm`, `persistencia-odm` ← `integrador`. Os módulos 1 e 2 **não dependem um do outro**.

**Tecnologias:** Java 17, Maven 3.9, Apache Camel 4.18 (LTS), ORMLite 6.1 + sqlite-jdbc, Morphia 2.4 + MongoDB 7, Redis + Lettuce 6.8, Jackson, JUnit 5, Awaitility, flapdoodle (MongoDB embarcado) e embedded-redis.

---

## 6. Compilação

**Pré-requisitos:** JDK 17 ou superior e Maven 3.9 ou superior.

```bash
git clone https://github.com/lucsgrcia/spd.git
cd spd/atividade-05-integracao
mvn clean install
```

Esse comando compila os 4 módulos, **executa os 30 testes** e gera três aplicações executáveis (cada uma com suas dependências em `target/lib/`):

| Jar | Aplicação |
|---|---|
| `persistencia-orm/target/vendas.jar` | Sistema de Vendas (CLI) |
| `persistencia-odm/target/crm.jar` | Sistema de CRM (CLI) |
| `integrador/target/integrador.jar` | Integrador |

> Os testes **não exigem Redis nem MongoDB instalados**: usam servidores embarcados. Na primeira execução, o MongoDB oficial é baixado para `~/.embedmongo`, o que leva cerca de 1 minuto. Para compilar sem testes, use `mvn clean install -DskipTests`.

---

## 7. Execução

Todos os comandos são executados **a partir da pasta `atividade-05-integracao/`**. Os arquivos SQLite ficam em `dados/`.

### 7.1 Infraestrutura (Redis + MongoDB)

Escolha uma opção:

```bash
# Opção A - Docker
docker compose up -d

# Opção B - sem Docker: Redis e MongoDB embarcados nas portas 6379/27017 (deixe o terminal aberto)
mvn -pl integrador exec:java@infra
```

### 7.2 Integrador (terminal 2)

```bash
java -jar integrador/target/integrador.jar
```

### 7.3 Sistemas (terminal 3)

```bash
# Sistema de Vendas (ORM)
java -jar persistencia-orm/target/vendas.jar criar-cliente "Maria Clara Souza" 529.982.247-25 15/03/1990 maria@exemplo.com "(62) 99876-5432"
java -jar persistencia-orm/target/vendas.jar atualizar-cliente 1 email=maria.souza@exemplo.com ativo=false
java -jar persistencia-orm/target/vendas.jar criar-pedido 1 "Notebook" 4599.90
java -jar persistencia-orm/target/vendas.jar listar-clientes
java -jar persistencia-orm/target/vendas.jar excluir-cliente 1

# Sistema de CRM (ODM)
java -jar persistencia-odm/target/crm.jar criar-contato "João Pedro" Lima 11144477735 1985-07-02 joao@exemplo.com +556232011234
java -jar persistencia-odm/target/crm.jar listar-contatos
java -jar persistencia-odm/target/crm.jar mostrar-documento <id>
java -jar persistencia-odm/target/crm.jar registrar-interacao <id> WHATSAPP "Pediu orçamento"
java -jar persistencia-odm/target/crm.jar atualizar-contato <id> status=inativo
java -jar persistencia-odm/target/crm.jar excluir-contato <id>

# Inspeção do integrador
java -jar integrador/target/integrador.jar canonico   # modelo canônico + mapeamento de ids
java -jar integrador/target/integrador.jar dlq        # mensagens no Dead Letter Channel
```

Rodando qualquer jar sem argumentos, ele lista os comandos disponíveis.

**Roteiro completo automatizado** (requer bash; no Windows, use o Git Bash): com a infraestrutura e o integrador no ar, execute `./scripts/demo.sh`.

### 7.4 Configuração

Valores padrão para execução local. Podem ser alterados com `-Dpropriedade=valor` ou com variável de ambiente:

| Propriedade | Variável | Padrão |
|---|---|---|
| `redis.url` | `REDIS_URL` | `redis://localhost:6379` |
| `mongo.url` | `MONGO_URL` | `mongodb://localhost:27017` |
| `mongo.banco` | `MONGO_BANCO` | `crm` |
| `vendas.db` | `VENDAS_DB` | `dados/vendas.db` |
| `integrador.db` | `INTEGRADOR_DB` | `dados/integrador.db` |

> **Windows:** se os acentos aparecerem trocados no console, execute `chcp 65001` antes ou passe `-Dfile.encoding=UTF-8` para o `java`.

---

## 8. Testes

`mvn clean install` (ou `mvn test`) executa **30 testes em 6 classes**. Todos passam (resumo em [`docs/execucao/testes-resumo.txt`](docs/execucao/testes-resumo.txt)).

| Classe | Testes | Infraestrutura | O que verifica |
|---|---|---|---|
| [`SistemaVendasTest`](persistencia-orm/src/test/java/br/ufg/inf/vendas/SistemaVendasTest.java) | 7 | SQLite temporário | CRUD no ORM; evento publicado com o formato nativo; exclusão em cascata dos pedidos; eventos desligados sem publicador; falha de publicação não desfaz a gravação |
| [`SistemaCrmTest`](persistencia-odm/src/test/java/br/ufg/inf/crm/SistemaCrmTest.java) | 6 | MongoDB embarcado | CRUD no ODM; subdocumentos/arrays; ObjectId → hex no evento; atualização preserva interações e contatos secundários |
| [`TradutoresTest`](integrador/src/test/java/br/ufg/inf/integrador/tradutores/TradutoresTest.java) | 6 | nenhuma | Regras de normalização e os 4 tradutores; ida e volta pelo canônico; rejeição de dados inválidos |
| [`RotasIntegracaoTest`](integrador/src/test/java/br/ufg/inf/integrador/RotasIntegracaoTest.java) | 8 | SQLite + MongoDB | CREATE/UPDATE/DELETE nos dois sentidos; preservação de dados exclusivos; **sem eco**; **idempotência** (reentrega de CREATE após DELETE não recria); **filtro** de `Pedido`; **DLQ** para JSON/CPF inválido; **vínculo pelo CPF** sem duplicar |
| [`ReentregaEDeadLetterTest`](integrador/src/test/java/br/ufg/inf/integrador/ReentregaEDeadLetterTest.java) | 2 | SQLite | Destino que falha: 2 falhas são superadas pelas reentregas; falha persistente gera 4 tentativas e vai para a DLQ com a mensagem original, sem confirmar o canônico |
| [`FluxoRedisPontaAPontaTest`](integrador/src/test/java/br/ufg/inf/integrador/FluxoRedisPontaAPontaTest.java) | 1 | **Redis + MongoDB + SQLite** | Fluxo completo pelo canal Pub/Sub real: Vendas→CRM, CRM→Vendas, exclusão e mensagem quebrada na lista Redis da DLQ |

Para rodar só um módulo ou uma classe:

```bash
mvn -pl integrador test -Dtest=RotasIntegracaoTest
```

---

## 9. Exemplos de execução bem-sucedida

Saídas **reais** de `./scripts/demo.sh` com o integrador em execução (Windows 11, Java 17, infraestrutura embarcada). Os arquivos completos estão em [`docs/execucao/`](docs/execucao/):

- [`demo-saida.txt`](docs/execucao/demo-saida.txt): saída das aplicações Vendas e CRM
- [`integrador-log.txt`](docs/execucao/integrador-log.txt): log do integrador no mesmo período
- [`testes-resumo.txt`](docs/execucao/testes-resumo.txt): resultado dos testes

### 9.1 Inicialização do integrador

```
20:07:57.435 INFO  [AbstractCamelContext] Routes startup (total:11)
20:07:57.435 INFO  [AbstractCamelContext]     Started entrada-redis (seda://eventos-recebidos)
20:07:57.435 INFO  [AbstractCamelContext]     Started recepcao (direct://recepcao)
20:07:57.435 INFO  [AbstractCamelContext]     Started receptor-idempotente (direct://deduplicacao)
20:07:57.435 INFO  [AbstractCamelContext]     Started roteador-por-conteudo (direct://roteador)
20:07:57.435 INFO  [AbstractCamelContext]     Started vendas-para-crm (direct://vendas-para-crm)
20:07:57.435 INFO  [AbstractCamelContext]     Started vendas-para-crm-upsert (direct://vendas-para-crm-upsert)
20:07:57.435 INFO  [AbstractCamelContext]     Started vendas-para-crm-exclusao (direct://vendas-para-crm-exclusao)
20:07:57.435 INFO  [AbstractCamelContext]     Started crm-para-vendas (direct://crm-para-vendas)
20:07:57.435 INFO  [AbstractCamelContext]     Started crm-para-vendas-upsert (direct://crm-para-vendas-upsert)
20:07:57.435 INFO  [AbstractCamelContext]     Started crm-para-vendas-exclusao (direct://crm-para-vendas-exclusao)
20:07:57.435 INFO  [AbstractCamelContext]     Started dead-letter-channel (direct://dead-letter)
20:07:57.435 INFO  [AbstractCamelContext] Apache Camel 4.18.6 (integrador) started in 13ms (build:0ms init:0ms start:13ms)
20:07:57.824 INFO  [AssinanteRedis] Assinando o canal Redis 'crud-eventos'
20:07:57.824 INFO  [IntegradorApp] Integrador pronto. Aguardando eventos (Ctrl+C para encerrar)...
```

### 9.2 Vendas (ORM) → CRM (ODM): criação

Aplicação de Vendas:
```
INFO  [PublicadorRedis] Evento publicado em 'crud-eventos' (1 assinante(s)): CREATE Cliente#1 (origem VENDAS, evento e334572c-...)
[VENDAS] Cliente criado: Cliente{id=1, nome='Maria Clara Souza', cpf=529.982.247-25, nascimento=15/03/1990, email=Maria@Exemplo.com, telefone=(62) 99876-5432, ativo=true}
```
Integrador:
```
20:08:24.734 INFO  [recepcao] [RECEBIDO] CREATE Cliente#1 de VENDAS (evento e334572c-7cab-4f3f-a6d1-ba89e9454711)
20:08:24.788 INFO  [AdaptadorCrm] [CRM] contato criado: Contato{id=6b0f536876bbf972849dd2bb, nome=Maria / Clara Souza, documento=52998224725, nascimento=1990-03-15, emails=[maria@exemplo.com], telefones=[+5562998765432], status=ATIVO, interacoes=0}
20:08:24.808 INFO  [vendas-para-crm-upsert] [SINCRONIZADO] CREATE VENDAS#1 -> CRM#6b0f536876bbf972849dd2bb (canônico 75dc730f-9fc0-428a-922d-dd4a95d8a1f0)
```
Repare nas traduções: nome separado, CPF sem máscara, data ISO, e-mail em minúsculas e telefone em E.164.

### 9.3 CRM (ODM) → Vendas (ORM): criação

```
[CRM] Contato criado: Contato{id=6b0f537135fa1d4da2a0051c, nome=João Pedro / Lima, documento=11144477735, nascimento=1985-07-02, ...}

[recepcao] [RECEBIDO] CREATE Contato#6b0f537135fa1d4da2a0051c de CRM (evento e1611c6d-...)
[AdaptadorVendas] [VENDAS] cliente criado: Cliente{id=2, nome='João Pedro Lima', cpf=111.444.777-35, nascimento=02/07/1985, email=joao@exemplo.com, telefone=(62) 3201-1234, ativo=true}
[crm-para-vendas-upsert] [SINCRONIZADO] CREATE CRM#6b0f537135fa1d4da2a0051c -> VENDAS#2 (canônico 584f4481-...)
```

### 9.4 Alteração só em dado exclusivo do CRM (nenhuma escrita desnecessária)

```
[CRM] Interação registrada: Contato{id=6b0f5368..., ..., interacoes=1}

[recepcao] [RECEBIDO] UPDATE Contato#6b0f536876bbf972849dd2bb de CRM (evento fa2c0a50-...)
[crm-para-vendas-upsert] [SEM ALTERACAO] dados compartilhados de CRM#6b0f536876bbf972849dd2bb não mudaram; nada a enviar
```

### 9.5 Atualização no Vendas preserva os dados exclusivos do CRM

```
[VENDAS] Cliente atualizado: Cliente{id=1, ..., email=maria.souza@exemplo.com, telefone=(62) 98888-1111, ativo=true}

[AdaptadorCrm] [CRM] contato atualizado: Contato{id=6b0f5368..., emails=[maria.souza@exemplo.com], telefones=[+5562988881111], status=ATIVO, interacoes=1}
[vendas-para-crm-upsert] [SINCRONIZADO] UPDATE VENDAS#1 -> CRM#6b0f536876bbf972849dd2bb (canônico 75dc730f-...)
```
Documento no MongoDB depois da atualização. A interação registrada no CRM foi mantida:
```json
{"id":"6b0f536876bbf972849dd2bb","nome":{"primeiro":"Maria","sobrenome":"Clara Souza"},"documento":"52998224725",
 "nascimento":"1990-03-15","emails":["maria.souza@exemplo.com"],"telefones":["+5562988881111"],"status":"ATIVO",
 "interacoes":[{"quando":"2026-12-01T20:08:41","canal":"WHATSAPP","descricao":"Pediu catálogo de notebooks"}]}
```

### 9.6 Message Filter: entidade não compartilhada

```
[VENDAS] Pedido criado: Pedido{id=1, cliente=1, descricao='Notebook', valor=4599,90, data=2026-12-01}

[recepcao] [RECEBIDO] CREATE Pedido#1 de VENDAS (evento 68745c79-...)
[recepcao] [FILTRADO] Pedido não pertence ao modelo canônico; evento descartado
```

### 9.7 Status: CRM inativa o contato → Vendas recebe `ativo=false`

```
[AdaptadorVendas] [VENDAS] cliente atualizado: Cliente{id=2, nome='João Pedro Lima', ..., ativo=false}
[crm-para-vendas-upsert] [SINCRONIZADO] UPDATE CRM#6b0f537135fa1d4da2a0051c -> VENDAS#2 (canônico 584f4481-...)
```

### 9.8 Mensagem inválida → Dead Letter Channel

```
[recepcao] [RECEBIDO] CREATE Cliente#3 de VENDAS (evento dcf63688-...)
WARN  [vendas-para-crm-upsert] [INVALIDA] CPF inválido: 123
ERROR [dead-letter-channel] [DLQ] mensagem desviada para o Dead Letter Channel: CPF inválido: 123
```
Conteúdo da lista Redis (`integrador.jar dlq`). A mensagem original fica guardada para análise e reprocessamento:
```
[INTEGRADOR] 1 mensagem(ns) na lista Redis 'crud-eventos:dlq':
  {"registradoEm":"2026-12-01T23:09:00.322495300Z","erro":"DadosInvalidosException: CPF inválido: 123",
   "rota":"vendas-para-crm-upsert","mensagemOriginal":"{\"idEvento\":\"dcf63688-...\",\"origem\":\"VENDAS\",...}"}
```

### 9.9 Exclusão CRM → Vendas

```
[CRM] Contato excluído: Contato{id=6b0f537135fa1d4da2a0051c, nome=João Pedro / Lima, ...}

[recepcao] [RECEBIDO] DELETE Contato#6b0f537135fa1d4da2a0051c de CRM (evento c366c2ce-...)
[AdaptadorVendas] [VENDAS] cliente excluído: Cliente{id=2, nome='João Pedro Lima', ...}
[crm-para-vendas-exclusao] [SINCRONIZADO] DELETE CRM#6b0f537135fa1d4da2a0051c -> VENDAS#2
```

### 9.10 Estado final do modelo canônico

```
[INTEGRADOR] Modelo canônico (tabela cliente_canonico):
  ClienteCanonico{idCanonico=75dc730f-9fc0-428a-922d-dd4a95d8a1f0, prenome='Maria', sobrenome='Clara Souza', cpf=52998224725,
                  dataNascimento=1990-03-15, email=maria.souza@exemplo.com, telefone=+5562988881111, ativo=true}
[INTEGRADOR] Mapeamento de identificadores (tabela mapeamento_id):
  MapeamentoId{idCanonico=75dc730f-9fc0-428a-922d-dd4a95d8a1f0, idVendas=1, idCrm=6b0f536876bbf972849dd2bb,
               ultimaAtualizacao=2026-12-01T23:08:45.806013200Z, origem=VENDAS}
```
O João foi excluído, então só a Maria permanece no canônico. O "Fulano" com CPF inválido nunca entrou.

### 9.11 Testes

```
[INFO] Tests run: 7, Failures: 0, Errors: 0, Skipped: 0 -- in br.ufg.inf.vendas.SistemaVendasTest
[INFO] Tests run: 6, Failures: 0, Errors: 0, Skipped: 0 -- in br.ufg.inf.crm.SistemaCrmTest
[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0 -- in br.ufg.inf.integrador.FluxoRedisPontaAPontaTest
[INFO] Tests run: 2, Failures: 0, Errors: 0, Skipped: 0 -- in br.ufg.inf.integrador.ReentregaEDeadLetterTest
[INFO] Tests run: 8, Failures: 0, Errors: 0, Skipped: 0 -- in br.ufg.inf.integrador.RotasIntegracaoTest
[INFO] Tests run: 6, Failures: 0, Errors: 0, Skipped: 0 -- in br.ufg.inf.integrador.tradutores.TradutoresTest
[INFO] BUILD SUCCESS
```

---

## 10. Decisões de projeto, limitações e trabalhos futuros

### 10.1 Decisões

- **Assinatura do Redis com Lettuce, não com o componente Camel.** Mesma escolha do tutorial de referência, no qual o `camel-spring-redis` não funcionou bem. O assinante deposita as mensagens em uma fila `seda:` com **um único consumidor**, o que libera a thread de I/O do Lettuce e **preserva a ordem** dos eventos.
- **Evento com o modelo nativo, tradução no integrador.** Os sistemas publicam o próprio objeto em JSON. Assim eles não precisam conhecer o modelo canônico, e todo o conhecimento de integração fica em um só lugar.
- **Confirmação do canônico só depois da escrita no destino.** Se o destino falhar, o mapeamento não "mente" que a sincronização aconteceu.
- **Correspondência pela chave natural (CPF).** Quando não há mapeamento, o adaptador do destino procura um registro com o mesmo CPF antes de criar outro. Isso evita duplicar clientes que já existiam nos dois sistemas antes da integração.
- **Adaptadores in-process.** O integrador usa as camadas de persistência dos módulos 1 e 2 como bibliotecas, com a publicação desligada. É simples e não exige que os sistemas exponham APIs. Em produção, o equivalente seria uma API REST de cada sistema, como no tutorial II, ou componentes Camel de banco (`camel-sql`, `camel-mongodb`).

### 10.2 Limitações conhecidas

| Limitação | Consequência | Evolução sugerida |
|---|---|---|
| Redis Pub/Sub é *fire-and-forget* | Eventos publicados com o integrador parado se perdem. O publicador avisa: `nenhum assinante estava ouvindo` | **Redis Streams** (consumer groups + ACK) ou **Transactional Outbox** |
| Falha ao publicar (Redis fora) não é reprocessada | A gravação local fica, mas o outro sistema não é notificado | Outbox + reenvio |
| Repositório idempotente em memória | Após reiniciar, o histórico de `idEvento` se perde (mitigado pelo `[SEM ALTERACAO]` e pelo mapeamento) | Repositório idempotente persistente (JDBC/Redis) |
| Concorrência: última escrita vence | Edições simultâneas nos dois sistemas: prevalece a última processada | Versionamento/vetor de versões no canônico |
| Tradução do nome com perda | `{primeiro: "João Pedro", sobrenome: "Lima"}` → `"João Pedro Lima"`; se editado no Vendas, volta como `"João"` / `"Pedro Lima"` | Guardar a divisão original no canônico |
| Busca por CPF no Vendas depende da máscara | CPF digitado sem máscara no Vendas não é encontrado na correspondência por chave natural | Normalizar o CPF também na gravação do Vendas |
| DLQ sem reprocessador | Mensagens na `crud-eventos:dlq` precisam ser reenviadas manualmente | Rota de reprocessamento acionada por comando |
| Só `Cliente`/`Contato` integrados | Outras entidades são filtradas | Novos pares de tradutores + entradas em `ENTIDADES_COMPARTILHADAS` |

---

## 11. Referências

1. HOHPE, Gregor; WOOLF, Bobby. *Enterprise Integration Patterns: Designing, Building, and Deploying Messaging Solutions*. Addison-Wesley, 2004. Catálogo online: <https://www.enterpriseintegrationpatterns.com/>
2. AKIRA, Marcelo. *Integrador Redis I: Arquitetura Pub/Sub e código-fonte básico para sincronização de CRUD entre ORM e ODM*. <https://github.com/marceloakira/tutorials/tree/main/integrador-redis>
3. AKIRA, Marcelo. *Integrador Redis II: Transformação de modelos com Apache Camel*. <https://github.com/marceloakira/tutorials/tree/main/integrador-redis2>
4. Apache Camel: documentação de rotas, EIPs e componentes. <https://camel.apache.org/manual/>
5. ORMLite. <https://ormlite.com/> · Morphia. <https://morphia.dev/> · Lettuce. <https://lettuce.io/>
6. McMURTRY, D. et al. *Data Access for Highly-Scalable Solutions: Using SQL, NoSQL, and Polyglot Persistence*. Microsoft patterns & practices, 2013.
