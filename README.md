# Software para Persistência de Dados

Repositório das atividades da disciplina **Software para Persistência de Dados**. Cada atividade fica em uma pasta própria, com seu projeto Maven e seu README.

| Pasta | Atividade | Tecnologias |
|---|---|---|
| [`barbearia-orm/`](barbearia-orm/) | Sistema de agendamento de barbearia: modelagem (diagramas de classes e ER) e camada de persistência ORM com relações 1:1, 1:N e N:M | Java, JPA/Hibernate, H2, JUnit, Jupyter (IJava) |
| [`atividade-05-integracao/`](atividade-05-integracao/) | Integração entre camadas de persistência distintas (ORM × ODM) com rotas, canal Pub/Sub, processadores e modelo canônico de dados | Java 17, Apache Camel, ORMLite + SQLite, Morphia + MongoDB, Redis |

## Como usar

```bash
git clone https://github.com/lucsgrcia/spd.git
cd spd/<pasta-da-atividade>
mvn clean install
```

As instruções de execução e teste de cada atividade estão no README da respectiva pasta.
