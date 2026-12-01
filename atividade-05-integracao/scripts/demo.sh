#!/usr/bin/env bash
# Roteiro de demonstração da integração ORM <-> ODM.
#
# Pré-requisitos (ver README, seção "Execução"):
#   1. Redis e MongoDB no ar:   docker compose up -d   (ou: mvn -pl integrador exec:java@infra)
#   2. Projeto compilado:       mvn clean install
#   3. Integrador rodando em outro terminal:   java -jar integrador/target/integrador.jar
#
# Uso (Git Bash no Windows, ou qualquer shell bash):   ./scripts/demo.sh
set -euo pipefail
cd "$(dirname "$0")/.."

JAVA="java -Dfile.encoding=UTF-8"
VENDAS="$JAVA -jar persistencia-orm/target/vendas.jar"
CRM="$JAVA -jar persistencia-odm/target/crm.jar"
INTEGRADOR="$JAVA -jar integrador/target/integrador.jar"

passo() { echo; echo "=================================================================="; echo "$*"; echo "=================================================================="; }
aguardar() { sleep 1; }   # a entrega pelo canal é assíncrona

passo "1. Vendas (ORM/SQLite) cadastra um cliente"
$VENDAS criar-cliente "Maria Clara Souza" 529.982.247-25 15/03/1990 Maria@Exemplo.com "(62) 99876-5432"
aguardar
echo "--- CRM (ODM/MongoDB) depois da integração:"
$CRM listar-contatos
ID_MARIA=$($CRM listar-contatos | grep -o 'id=[0-9a-f]\{24\}' | head -1 | cut -d= -f2)
echo "--- documento no MongoDB:"
$CRM mostrar-documento "$ID_MARIA"

passo "2. CRM (ODM/MongoDB) cadastra um contato"
$CRM criar-contato "João Pedro" Lima 11144477735 1985-07-02 joao@exemplo.com +556232011234
ID_JOAO=$($CRM listar-contatos | grep 'João Pedro' | grep -o 'id=[0-9a-f]\{24\}' | cut -d= -f2)
aguardar
echo "--- Vendas (ORM/SQLite) depois da integração:"
$VENDAS listar-clientes

passo "3. CRM registra uma interação (dado exclusivo do CRM: nada muda no Vendas)"
$CRM registrar-interacao "$ID_MARIA" WHATSAPP "Pediu catálogo de notebooks"
aguardar

passo "4. Vendas atualiza e-mail e telefone da Maria"
$VENDAS atualizar-cliente 1 email=maria.souza@exemplo.com "telefone=(62) 98888-1111"
aguardar
echo "--- documento no MongoDB (e-mail/telefone atualizados, interação preservada):"
$CRM mostrar-documento "$ID_MARIA"

passo "5. Vendas registra um pedido (entidade não compartilhada: filtrada pelo integrador)"
$VENDAS criar-pedido 1 "Notebook" 4599.90
aguardar

passo "6. CRM inativa o João"
$CRM atualizar-contato "$ID_JOAO" status=inativo
aguardar
$VENDAS listar-clientes

passo "7. Vendas cadastra cliente com CPF inválido (vai para o Dead Letter Channel)"
$VENDAS criar-cliente "Fulano de Tal" 123 01/01/2000 fulano@exemplo.com "(62) 90000-0000"
aguardar
$INTEGRADOR dlq

passo "8. CRM exclui o João (exclusão propagada ao Vendas)"
$CRM excluir-contato "$ID_JOAO"
aguardar
$VENDAS listar-clientes

passo "9. Estado final do integrador: modelo canônico e mapeamento de identificadores"
$INTEGRADOR canonico
