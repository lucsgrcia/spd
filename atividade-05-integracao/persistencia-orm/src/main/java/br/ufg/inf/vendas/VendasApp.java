package br.ufg.inf.vendas;

import br.ufg.inf.comum.Configuracao;
import br.ufg.inf.comum.PublicadorRedis;
import br.ufg.inf.vendas.modelo.Cliente;
import br.ufg.inf.vendas.modelo.Pedido;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

/**
 * Aplicação de linha de comando do Sistema de Vendas (Módulo 1 - ORM).
 *
 * <pre>
 * java -jar persistencia-orm/target/vendas.jar criar-cliente "Maria Clara Souza" 529.982.247-25 15/03/1990 maria@exemplo.com "(62) 99876-5432"
 * java -jar persistencia-orm/target/vendas.jar atualizar-cliente 1 email=maria.souza@exemplo.com ativo=false
 * java -jar persistencia-orm/target/vendas.jar criar-pedido 1 "Notebook" 4599.90
 * java -jar persistencia-orm/target/vendas.jar listar-clientes
 * java -jar persistencia-orm/target/vendas.jar excluir-cliente 1
 * </pre>
 */
public class VendasApp {

    public static void main(String[] args) {
        // cada aplicação tem seu arquivo de log; evita conflito de logback.xml no classpath do integrador
        if (System.getProperty("logback.configurationFile") == null) {
            System.setProperty("logback.configurationFile", "logback-vendas.xml");
        }
        if (args.length == 0) {
            ajuda();
            return;
        }
        try (PublicadorRedis publicador = new PublicadorRedis(Configuracao.redisUrl());
             SistemaVendas vendas = new SistemaVendas(Configuracao.arquivoVendas(), publicador)) {
            executar(vendas, args);
        } catch (IllegalArgumentException e) {
            System.out.println("Erro: " + e.getMessage());
            ajuda();
            System.exit(1);
        }
    }

    static void executar(SistemaVendas vendas, String[] args) {
        String comando = args[0];
        String[] p = Arrays.copyOfRange(args, 1, args.length);
        switch (comando) {
            case "criar-cliente" -> {
                exigir(p, 5, "criar-cliente <nomeCompleto> <cpf> <dd/MM/aaaa> <email> <telefone>");
                Cliente c = vendas.clientes().criar(new Cliente(p[0], p[1], p[2], p[3], p[4]));
                System.out.println("[VENDAS] Cliente criado: " + c);
            }
            case "atualizar-cliente" -> {
                exigir(p, 2, "atualizar-cliente <id> campo=valor [campo=valor...]");
                Cliente c = buscar(vendas, p[0]);
                for (String par : Arrays.copyOfRange(p, 1, p.length)) {
                    aplicar(c, par);
                }
                vendas.clientes().atualizar(c);
                System.out.println("[VENDAS] Cliente atualizado: " + c);
            }
            case "excluir-cliente" -> {
                exigir(p, 1, "excluir-cliente <id>");
                Cliente c = buscar(vendas, p[0]);
                vendas.excluirCliente(c);
                System.out.println("[VENDAS] Cliente excluído: " + c);
            }
            case "listar-clientes" -> {
                List<Cliente> todos = vendas.clientes().listarTodos();
                System.out.println("[VENDAS] " + todos.size() + " cliente(s) na tabela 'clientes' (SQLite):");
                todos.forEach(c -> System.out.println("  " + c));
            }
            case "criar-pedido" -> {
                exigir(p, 3, "criar-pedido <idCliente> <descricao> <valor>");
                Cliente c = buscar(vendas, p[0]);
                Pedido pedido = vendas.pedidos().criar(
                        new Pedido(c, p[1], Double.parseDouble(p[2]), LocalDate.now().toString()));
                System.out.println("[VENDAS] Pedido criado: " + pedido);
            }
            case "listar-pedidos" -> {
                List<Pedido> todos = vendas.pedidos().listarTodos();
                System.out.println("[VENDAS] " + todos.size() + " pedido(s):");
                todos.forEach(x -> System.out.println("  " + x));
            }
            default -> throw new IllegalArgumentException("comando desconhecido: " + comando);
        }
    }

    private static Cliente buscar(SistemaVendas vendas, String id) {
        return vendas.clientes().buscarPorId(Integer.valueOf(id))
                .orElseThrow(() -> new IllegalArgumentException("cliente " + id + " não encontrado"));
    }

    private static void aplicar(Cliente c, String par) {
        String[] kv = par.split("=", 2);
        if (kv.length != 2) {
            throw new IllegalArgumentException("use campo=valor: " + par);
        }
        switch (kv[0]) {
            case "nome" -> c.setNomeCompleto(kv[1]);
            case "cpf" -> c.setCpf(kv[1]);
            case "nascimento" -> c.setDataNascimento(kv[1]);
            case "email" -> c.setEmail(kv[1]);
            case "telefone" -> c.setTelefone(kv[1]);
            case "ativo" -> c.setAtivo(Boolean.parseBoolean(kv[1]));
            default -> throw new IllegalArgumentException(
                    "campo inválido: " + kv[0] + " (use nome, cpf, nascimento, email, telefone, ativo)");
        }
    }

    private static void exigir(String[] p, int minimo, String uso) {
        if (p.length < minimo) {
            throw new IllegalArgumentException("uso: " + uso);
        }
    }

    private static void ajuda() {
        System.out.println("""
                Sistema de Vendas (ORM: ORMLite + SQLite)
                Comandos:
                  criar-cliente <nomeCompleto> <cpf> <dd/MM/aaaa> <email> <telefone>
                  atualizar-cliente <id> campo=valor ...   (nome, cpf, nascimento, email, telefone, ativo)
                  excluir-cliente <id>
                  listar-clientes
                  criar-pedido <idCliente> <descricao> <valor>
                  listar-pedidos
                Configuração: -Dvendas.db=<arquivo> (padrão dados/vendas.db), -Dredis.url=<url>""");
    }
}
