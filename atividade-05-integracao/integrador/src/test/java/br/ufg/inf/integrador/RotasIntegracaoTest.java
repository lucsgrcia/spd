package br.ufg.inf.integrador;

import br.ufg.inf.comum.EventoCrud;
import br.ufg.inf.comum.Sistema;
import br.ufg.inf.crm.SistemaCrm;
import br.ufg.inf.crm.modelo.Contato;
import br.ufg.inf.crm.modelo.Interacao;
import br.ufg.inf.crm.modelo.Nome;
import br.ufg.inf.crm.modelo.StatusContato;
import br.ufg.inf.integrador.canonico.ClienteCanonico;
import br.ufg.inf.integrador.canonico.MapeamentoId;
import br.ufg.inf.integrador.dlq.DeadLetterEmMemoria;
import br.ufg.inf.vendas.SistemaVendas;
import br.ufg.inf.vendas.modelo.Cliente;
import br.ufg.inf.vendas.modelo.Pedido;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Testes das rotas Camel com as camadas de persistência reais (SQLite + MongoDB).
 * O canal Redis é substituído por uma lista: as aplicações publicam nela e o teste
 * entrega cada evento ao integrador ({@link #entregarEventos()}), de forma síncrona.
 */
class RotasIntegracaoTest {

    @TempDir
    Path tmp;

    private final List<EventoCrud> canal = new ArrayList<>();
    private final DeadLetterEmMemoria deadLetter = new DeadLetterEmMemoria();
    private Integrador integrador;
    private SistemaVendas vendas;   // "aplicação" de vendas, publicando eventos
    private SistemaCrm crm;         // "aplicação" de CRM, publicando eventos
    private String bancoCrm;

    @BeforeEach
    void iniciar() throws Exception {
        String mongo = MongoEmbarcado.url();
        bancoCrm = "crm_" + UUID.randomUUID().toString().substring(0, 8); // banco isolado por teste
        String arquivoVendas = tmp.resolve("vendas.db").toString();

        integrador = new Integrador(new ConfiguracaoIntegrador(null, null, mongo, bancoCrm, arquivoVendas,
                tmp.resolve("integrador.db").toString()), deadLetter).iniciar(10);
        vendas = new SistemaVendas(arquivoVendas, canal::add);
        crm = new SistemaCrm(mongo, bancoCrm, canal::add);
    }

    @AfterEach
    void encerrar() {
        crm.close();
        vendas.close();
        integrador.close();
    }

    /** Simula o canal Pub/Sub: entrega ao integrador os eventos publicados pelas aplicações. */
    private void entregarEventos() {
        List<EventoCrud> pendentes = new ArrayList<>(canal);
        canal.clear();
        pendentes.forEach(e -> integrador.enviar(e.paraJson()));
    }

    private static Cliente maria() {
        return new Cliente("Maria Clara Souza", "529.982.247-25", "15/03/1990",
                "Maria@Exemplo.com", "(62) 99876-5432");
    }

    private MapeamentoId mapeamentoDe(Sistema sistema, Object idLocal) {
        return integrador.armazem().mapeamentoPorIdLocal(sistema, String.valueOf(idLocal)).orElseThrow();
    }

    @Test
    void clienteCriadoNoVendasViraContatoNoCrm() {
        Cliente cliente = vendas.clientes().criar(maria());
        entregarEventos();

        List<Contato> contatos = crm.contatos().listarTodos();
        assertEquals(1, contatos.size());
        Contato contato = contatos.get(0);
        assertEquals(new Nome("Maria", "Clara Souza"), contato.getNome());
        assertEquals("52998224725", contato.getDocumento());
        assertEquals(LocalDate.of(1990, 3, 15), contato.getNascimento());
        assertEquals(List.of("maria@exemplo.com"), contato.getEmails());
        assertEquals(List.of("+5562998765432"), contato.getTelefones());
        assertEquals(StatusContato.ATIVO, contato.getStatus());

        MapeamentoId mapeamento = mapeamentoDe(Sistema.VENDAS, cliente.getId());
        assertEquals(contato.getId().toHexString(), mapeamento.getIdCrm());
        ClienteCanonico canonico = integrador.armazem().canonico(mapeamento.getIdCanonico()).orElseThrow();
        assertEquals("1990-03-15", canonico.getDataNascimento());
        assertEquals("52998224725", canonico.getCpf());

        assertTrue(canal.isEmpty(), "a escrita do integrador não pode gerar eco no canal");
        assertTrue(deadLetter.registros().isEmpty());
    }

    @Test
    void atualizacaoNoVendasPreservaDadosExclusivosDoCrm() {
        Cliente cliente = vendas.clientes().criar(maria());
        entregarEventos();

        // no CRM: registra interação e e-mail secundário (dados que o Vendas não conhece)
        Contato contato = crm.contatos().listarTodos().get(0);
        contato.getInteracoes().add(new Interacao("TELEFONE", "Cliente ligou pedindo catálogo"));
        contato.getEmails().add("maria.trabalho@empresa.com");
        crm.contatos().atualizar(contato);
        entregarEventos(); // dados compartilhados não mudaram -> integrador não grava nada no Vendas

        cliente.setEmail("maria.souza@exemplo.com");
        cliente.setAtivo(false);
        vendas.clientes().atualizar(cliente);
        entregarEventos();

        Contato lido = crm.contatos().buscarPorId(contato.getId().toHexString()).orElseThrow();
        assertEquals(List.of("maria.souza@exemplo.com", "maria.trabalho@empresa.com"), lido.getEmails());
        assertEquals(1, lido.getInteracoes().size());
        assertEquals(StatusContato.INATIVO, lido.getStatus());
        assertEquals(1, crm.contatos().listarTodos().size());
    }

    @Test
    void contatoCriadoNoCrmViraClienteNoVendas() {
        Contato contato = crm.contatos().criar(new Contato(new Nome("João Pedro", "Lima"), "11144477735",
                LocalDate.of(1985, 7, 2), "joao@exemplo.com", "+556232011234"));
        entregarEventos();

        List<Cliente> clientes = vendas.clientes().listarTodos();
        assertEquals(1, clientes.size());
        Cliente cliente = clientes.get(0);
        assertEquals("João Pedro Lima", cliente.getNomeCompleto());
        assertEquals("111.444.777-35", cliente.getCpf());
        assertEquals("02/07/1985", cliente.getDataNascimento());
        assertEquals("joao@exemplo.com", cliente.getEmail());
        assertEquals("(62) 3201-1234", cliente.getTelefone());
        assertTrue(cliente.isAtivo());
        assertEquals(String.valueOf(cliente.getId()),
                mapeamentoDe(Sistema.CRM, contato.getId().toHexString()).getIdVendas());
    }

    @Test
    void exclusaoEhPropagadaNosDoisSentidos() {
        Cliente cliente = vendas.clientes().criar(maria());
        entregarEventos();
        assertEquals(1, crm.contatos().listarTodos().size());

        vendas.excluirCliente(cliente);
        entregarEventos();
        assertTrue(crm.contatos().listarTodos().isEmpty());
        assertTrue(integrador.armazem().listarMapeamentos().isEmpty());

        Contato contato = crm.contatos().criar(new Contato(new Nome("Ana", "Beatriz Rocha"), "39053344705",
                LocalDate.of(1992, 11, 20), "ana@exemplo.com", "+5562988887777"));
        entregarEventos();
        assertEquals(1, vendas.clientes().listarTodos().size());

        crm.contatos().excluir(contato);
        entregarEventos();
        assertTrue(vendas.clientes().listarTodos().isEmpty());
        assertTrue(integrador.armazem().listarCanonicos().isEmpty());
    }

    @Test
    void eventoDuplicadoNaoEhAplicadoDuasVezes() {
        Cliente cliente = vendas.clientes().criar(maria());
        String eventoCreate = canal.get(0).paraJson();
        entregarEventos();
        vendas.excluirCliente(cliente);
        entregarEventos();
        assertTrue(crm.contatos().listarTodos().isEmpty());

        // reentrega do mesmo CREATE (ex.: publicador repetiu a mensagem): sem o Receptor
        // Idempotente o contato seria recriado no CRM
        integrador.enviar(eventoCreate);

        assertTrue(crm.contatos().listarTodos().isEmpty());
    }

    @Test
    void entidadeNaoCompartilhadaEhFiltrada() {
        Cliente cliente = vendas.clientes().criar(maria());
        entregarEventos();

        vendas.pedidos().criar(new Pedido(cliente, "Notebook", 4599.90, "2026-12-01"));
        assertEquals("Pedido", canal.get(0).getEntidade());
        entregarEventos();

        assertEquals(1, crm.contatos().listarTodos().size());
        assertEquals(1, integrador.armazem().listarMapeamentos().size());
        assertTrue(deadLetter.registros().isEmpty());
    }

    @Test
    void mensagensInvalidasVaoParaODeadLetterChannel() {
        integrador.enviar("isto não é JSON");
        assertEquals(1, deadLetter.registros().size());
        assertTrue(deadLetter.registros().get(0).contains("não é um EventoCrud válido"));

        vendas.clientes().criar(new Cliente("Fulano de Tal", "123", "01/01/2000", "f@x.com", "(62) 99999-0000"));
        entregarEventos();

        assertEquals(2, deadLetter.registros().size());
        assertTrue(deadLetter.registros().get(1).contains("CPF inválido"));
        assertTrue(crm.contatos().listarTodos().isEmpty());
    }

    @Test
    void clienteJaCadastradoNosDoisSistemasEhVinculadoPeloCpf() {
        // a mesma pessoa foi cadastrada no CRM antes de a integração existir (sem evento)
        try (SistemaCrm crmLegado = new SistemaCrm(MongoEmbarcado.url(), bancoCrm, null)) {
            crmLegado.contatos().criar(new Contato(new Nome("Maria", "C. Souza"), "52998224725",
                    LocalDate.of(1990, 3, 15), "maria.antigo@exemplo.com", "+5562998765432"));
        }
        Cliente cliente = vendas.clientes().criar(maria());
        entregarEventos();

        List<Contato> contatos = crm.contatos().listarTodos();
        assertEquals(1, contatos.size(), "não pode duplicar o contato");
        assertEquals("Clara Souza", contatos.get(0).getNome().getSobrenome());
        assertEquals(contatos.get(0).getId().toHexString(), mapeamentoDe(Sistema.VENDAS, cliente.getId()).getIdCrm());
    }
}
