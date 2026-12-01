package br.ufg.inf.vendas.modelo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.j256.ormlite.field.DatabaseField;
import com.j256.ormlite.table.DatabaseTable;

/**
 * Pedido de venda (N:1 com Cliente). Existe apenas no Sistema de Vendas:
 * seus eventos são publicados, mas o integrador os descarta (Message Filter).
 */
@DatabaseTable(tableName = "pedidos")
public class Pedido {

    @DatabaseField(generatedId = true)
    private Integer id;

    @DatabaseField(foreign = true, canBeNull = false, columnName = "cliente_id")
    private Cliente cliente;

    @DatabaseField
    private String descricao;

    @DatabaseField
    private double valorTotal;

    @DatabaseField
    private String dataPedido;

    public Pedido() {
    }

    public Pedido(Cliente cliente, String descricao, double valorTotal, String dataPedido) {
        this.cliente = cliente;
        this.descricao = descricao;
        this.valorTotal = valorTotal;
        this.dataPedido = dataPedido;
    }

    public Integer getId() { return id; }

    @JsonIgnore
    public Cliente getCliente() { return cliente; }

    /** No JSON do evento o relacionamento aparece apenas como chave estrangeira. */
    public Integer getIdCliente() { return cliente == null ? null : cliente.getId(); }

    public String getDescricao() { return descricao; }
    public double getValorTotal() { return valorTotal; }
    public String getDataPedido() { return dataPedido; }

    @Override
    public String toString() {
        return String.format("Pedido{id=%d, cliente=%s, descricao='%s', valor=%.2f, data=%s}",
                id, getIdCliente(), descricao, valorTotal, dataPedido);
    }
}
