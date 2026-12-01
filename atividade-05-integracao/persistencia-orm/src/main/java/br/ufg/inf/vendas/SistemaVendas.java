package br.ufg.inf.vendas;

import br.ufg.inf.comum.PublicadorEventos;
import br.ufg.inf.vendas.modelo.Cliente;
import br.ufg.inf.vendas.modelo.Pedido;
import br.ufg.inf.vendas.persistencia.BancoDeDados;
import br.ufg.inf.vendas.persistencia.Repositorio;

import java.util.List;

/**
 * Fachada da camada de persistência do Sistema de Vendas (Módulo 1).
 * Agrupa o banco SQLite e os repositórios de cada entidade.
 */
public class SistemaVendas implements AutoCloseable {

    private final BancoDeDados banco;
    private final Repositorio<Cliente, Integer> clientes;
    private final Repositorio<Pedido, Integer> pedidos;

    /**
     * @param arquivoBanco caminho do arquivo SQLite
     * @param publicador   publicador de eventos, ou {@code null} para não publicar
     */
    public SistemaVendas(String arquivoBanco, PublicadorEventos publicador) {
        this.banco = new BancoDeDados(arquivoBanco);
        this.clientes = new Repositorio<>(banco.getConexao(), Cliente.class, publicador);
        this.pedidos = new Repositorio<>(banco.getConexao(), Pedido.class, publicador);
    }

    public Repositorio<Cliente, Integer> clientes() {
        return clientes;
    }

    public Repositorio<Pedido, Integer> pedidos() {
        return pedidos;
    }

    public List<Pedido> pedidosDoCliente(Cliente cliente) {
        return pedidos.buscarPorCampo("cliente_id", cliente.getId());
    }

    /** Exclui o cliente e, antes, os pedidos dele (exclusão em cascata feita pela aplicação). */
    public void excluirCliente(Cliente cliente) {
        for (Pedido pedido : pedidosDoCliente(cliente)) {
            pedidos.excluir(pedido);
        }
        clientes.excluir(cliente);
    }

    public BancoDeDados banco() {
        return banco;
    }

    @Override
    public void close() {
        banco.close();
    }
}
