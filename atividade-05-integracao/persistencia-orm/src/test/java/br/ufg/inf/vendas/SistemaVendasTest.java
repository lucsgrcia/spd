package br.ufg.inf.vendas;

import br.ufg.inf.comum.EventoCrud;
import br.ufg.inf.comum.Operacao;
import br.ufg.inf.comum.Sistema;
import br.ufg.inf.vendas.modelo.Cliente;
import br.ufg.inf.vendas.modelo.Pedido;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Testes da camada ORM: CRUD no SQLite e publicação dos eventos correspondentes. */
class SistemaVendasTest {

    @TempDir
    Path tmp;

    private final List<EventoCrud> eventos = new ArrayList<>();
    private SistemaVendas vendas;

    @BeforeEach
    void abrir() {
        vendas = new SistemaVendas(tmp.resolve("vendas.db").toString(), eventos::add);
    }

    @AfterEach
    void fechar() {
        vendas.close();
    }

    private Cliente novaMaria() {
        return new Cliente("Maria Clara Souza", "529.982.247-25", "15/03/1990",
                "maria@exemplo.com", "(62) 99876-5432");
    }

    @Test
    void criarPersisteNoSqliteEPublicaEventoCreate() {
        Cliente c = vendas.clientes().criar(novaMaria());

        assertNotNull(c.getId());
        assertEquals("Maria Clara Souza", vendas.clientes().buscarPorId(c.getId()).orElseThrow().getNomeCompleto());

        assertEquals(1, eventos.size());
        EventoCrud e = eventos.get(0);
        assertEquals(Sistema.VENDAS, e.getOrigem());
        assertEquals("Cliente", e.getEntidade());
        assertEquals(Operacao.CREATE, e.getOperacao());
        assertEquals(String.valueOf(c.getId()), e.getIdOrigem());
        assertEquals("529.982.247-25", e.getDados().get("cpf").asText());
        assertEquals("15/03/1990", e.getDados().get("dataNascimento").asText());
        assertFalse(e.getDados().has("pedidos"), "coleção de pedidos não deve ir no evento");
        assertNotNull(e.getIdEvento());
    }

    @Test
    void atualizarPublicaEventoUpdateComDadosNovos() {
        Cliente c = vendas.clientes().criar(novaMaria());
        c.setEmail("maria.souza@exemplo.com");
        vendas.clientes().atualizar(c);

        assertEquals("maria.souza@exemplo.com",
                vendas.clientes().buscarPorId(c.getId()).orElseThrow().getEmail());
        EventoCrud e = eventos.get(1);
        assertEquals(Operacao.UPDATE, e.getOperacao());
        assertEquals("maria.souza@exemplo.com", e.getDados().get("email").asText());
    }

    @Test
    void excluirClienteRemoveOsPedidosEPublicaDelete() {
        Cliente c = vendas.clientes().criar(novaMaria());
        vendas.pedidos().criar(new Pedido(c, "Notebook", 4599.90, "2026-12-01"));
        vendas.pedidos().criar(new Pedido(c, "Mouse", 89.90, "2026-12-01"));
        assertEquals(2, vendas.pedidosDoCliente(c).size());

        vendas.excluirCliente(c);

        assertTrue(vendas.clientes().buscarPorId(c.getId()).isEmpty());
        assertTrue(vendas.pedidos().listarTodos().isEmpty());
        EventoCrud ultimo = eventos.get(eventos.size() - 1);
        assertEquals(Operacao.DELETE, ultimo.getOperacao());
        assertEquals("Cliente", ultimo.getEntidade());
        assertEquals(String.valueOf(c.getId()), ultimo.getIdOrigem());
    }

    @Test
    void eventoDePedidoLevaApenasAChaveEstrangeiraDoCliente() {
        Cliente c = vendas.clientes().criar(novaMaria());
        vendas.pedidos().criar(new Pedido(c, "Notebook", 4599.90, "2026-12-01"));

        EventoCrud e = eventos.get(1);
        assertEquals("Pedido", e.getEntidade());
        assertEquals(c.getId(), e.getDados().get("idCliente").asInt());
        assertFalse(e.getDados().has("cliente"));
    }

    @Test
    void semPublicadorNaoGeraEventos() {
        try (SistemaVendas silencioso = new SistemaVendas(tmp.resolve("outro.db").toString(), null)) {
            Cliente c = silencioso.clientes().criar(novaMaria());
            silencioso.clientes().atualizar(c);
            silencioso.excluirCliente(c);
        }
        assertTrue(eventos.isEmpty());
    }

    @Test
    void falhaNoPublicadorNaoDesfazGravacaoLocal() {
        try (SistemaVendas comFalha = new SistemaVendas(tmp.resolve("falha.db").toString(),
                e -> { throw new IllegalStateException("Redis fora do ar"); })) {
            Cliente c = comFalha.clientes().criar(novaMaria());
            assertTrue(comFalha.clientes().buscarPorId(c.getId()).isPresent());
        }
    }

    @Test
    void appDeLinhaDeComandoExecutaCrud() {
        VendasApp.executar(vendas, new String[]{"criar-cliente", "João Pedro Lima", "111.444.777-35",
                "02/07/1985", "joao@exemplo.com", "(62) 3201-1234"});
        VendasApp.executar(vendas, new String[]{"atualizar-cliente", "1", "ativo=false"});
        assertFalse(vendas.clientes().buscarPorId(1).orElseThrow().isAtivo());
        assertThrows(IllegalArgumentException.class,
                () -> VendasApp.executar(vendas, new String[]{"atualizar-cliente", "1", "idade=3"}));
    }
}
