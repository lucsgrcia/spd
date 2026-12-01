package br.ufg.inf.crm;

import br.ufg.inf.comum.Configuracao;
import br.ufg.inf.comum.PublicadorRedis;
import br.ufg.inf.crm.modelo.Contato;
import br.ufg.inf.crm.modelo.Interacao;
import br.ufg.inf.crm.modelo.Nome;
import br.ufg.inf.crm.modelo.StatusContato;
import br.ufg.inf.crm.persistencia.RepositorioContatos;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

/**
 * Aplicação de linha de comando do Sistema de CRM (Módulo 2 - ODM).
 *
 * <pre>
 * java -jar persistencia-odm/target/crm.jar criar-contato Ana "Beatriz Rocha" 39053344705 1992-11-20 ana@exemplo.com +5562988887777
 * java -jar persistencia-odm/target/crm.jar atualizar-contato &lt;id&gt; email=ana.rocha@exemplo.com
 * java -jar persistencia-odm/target/crm.jar registrar-interacao &lt;id&gt; WHATSAPP "Pediu orçamento"
 * java -jar persistencia-odm/target/crm.jar listar-contatos
 * java -jar persistencia-odm/target/crm.jar excluir-contato &lt;id&gt;
 * </pre>
 */
public class CrmApp {

    public static void main(String[] args) {
        if (System.getProperty("logback.configurationFile") == null) {
            System.setProperty("logback.configurationFile", "logback-crm.xml");
        }
        if (args.length == 0) {
            ajuda();
            return;
        }
        try (PublicadorRedis publicador = new PublicadorRedis(Configuracao.redisUrl());
             SistemaCrm crm = new SistemaCrm(Configuracao.mongoUrl(), Configuracao.mongoBanco(), publicador)) {
            executar(crm, args);
        } catch (IllegalArgumentException e) {
            System.out.println("Erro: " + e.getMessage());
            ajuda();
            System.exit(1);
        }
    }

    static void executar(SistemaCrm crm, String[] args) {
        RepositorioContatos contatos = crm.contatos();
        String comando = args[0];
        String[] p = Arrays.copyOfRange(args, 1, args.length);
        switch (comando) {
            case "criar-contato" -> {
                exigir(p, 6, "criar-contato <primeiroNome> <sobrenome> <cpf-11-digitos> <aaaa-MM-dd> <email> <telefone-E164>");
                Contato c = contatos.criar(new Contato(new Nome(p[0], p[1]), p[2], LocalDate.parse(p[3]), p[4], p[5]));
                System.out.println("[CRM] Contato criado: " + c);
            }
            case "atualizar-contato" -> {
                exigir(p, 2, "atualizar-contato <id> campo=valor [campo=valor...]");
                Contato c = buscar(contatos, p[0]);
                for (String par : Arrays.copyOfRange(p, 1, p.length)) {
                    aplicar(c, par);
                }
                contatos.atualizar(c);
                System.out.println("[CRM] Contato atualizado: " + c);
            }
            case "registrar-interacao" -> {
                exigir(p, 3, "registrar-interacao <id> <canal> <descricao>");
                Contato c = buscar(contatos, p[0]);
                c.getInteracoes().add(new Interacao(p[1], p[2]));
                contatos.atualizar(c);
                System.out.println("[CRM] Interação registrada: " + c);
            }
            case "excluir-contato" -> {
                exigir(p, 1, "excluir-contato <id>");
                Contato c = buscar(contatos, p[0]);
                contatos.excluir(c);
                System.out.println("[CRM] Contato excluído: " + c);
            }
            case "listar-contatos" -> {
                List<Contato> todos = contatos.listarTodos();
                System.out.println("[CRM] " + todos.size() + " contato(s) na coleção 'contatos' (MongoDB):");
                todos.forEach(c -> System.out.println("  " + c));
            }
            case "mostrar-documento" -> {
                exigir(p, 1, "mostrar-documento <id>");
                System.out.println(RepositorioContatos.paraJson(buscar(contatos, p[0])));
            }
            default -> throw new IllegalArgumentException("comando desconhecido: " + comando);
        }
    }

    private static Contato buscar(RepositorioContatos contatos, String id) {
        return contatos.buscarPorId(id)
                .orElseThrow(() -> new IllegalArgumentException("contato " + id + " não encontrado"));
    }

    private static void aplicar(Contato c, String par) {
        String[] kv = par.split("=", 2);
        if (kv.length != 2) {
            throw new IllegalArgumentException("use campo=valor: " + par);
        }
        switch (kv[0]) {
            case "primeiro" -> c.setNome(new Nome(kv[1], c.getNome().getSobrenome()));
            case "sobrenome" -> c.setNome(new Nome(c.getNome().getPrimeiro(), kv[1]));
            case "documento" -> c.setDocumento(kv[1]);
            case "nascimento" -> c.setNascimento(LocalDate.parse(kv[1]));
            case "email" -> c.definirEmailPrincipal(kv[1]);
            case "email-secundario" -> c.getEmails().add(kv[1]);
            case "telefone" -> c.definirTelefonePrincipal(kv[1]);
            case "status" -> c.setStatus(StatusContato.valueOf(kv[1].toUpperCase()));
            default -> throw new IllegalArgumentException("campo inválido: " + kv[0]
                    + " (use primeiro, sobrenome, documento, nascimento, email, email-secundario, telefone, status)");
        }
    }

    private static void exigir(String[] p, int minimo, String uso) {
        if (p.length < minimo) {
            throw new IllegalArgumentException("uso: " + uso);
        }
    }

    private static void ajuda() {
        System.out.println("""
                Sistema de CRM (ODM: Morphia + MongoDB)
                Comandos:
                  criar-contato <primeiroNome> <sobrenome> <cpf-11-digitos> <aaaa-MM-dd> <email> <telefone-E164>
                  atualizar-contato <id> campo=valor ...  (primeiro, sobrenome, documento, nascimento, email,
                                                          email-secundario, telefone, status)
                  registrar-interacao <id> <canal> <descricao>
                  excluir-contato <id>
                  listar-contatos
                  mostrar-documento <id>
                Configuração: -Dmongo.url=<url> (padrão mongodb://localhost:27017), -Dmongo.banco=crm, -Dredis.url=<url>""");
    }
}
