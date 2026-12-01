package br.ufg.inf.vendas.modelo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.j256.ormlite.dao.ForeignCollection;
import com.j256.ormlite.field.DatabaseField;
import com.j256.ormlite.field.ForeignCollectionField;
import com.j256.ormlite.table.DatabaseTable;

/**
 * Cliente do Sistema de Vendas, mapeado para a tabela relacional {@code clientes}.
 *
 * <p>Convenções próprias deste sistema (que o integrador precisa traduzir):</p>
 * <ul>
 *   <li>id inteiro autoincremento;</li>
 *   <li>nome em um único campo ({@code nomeCompleto});</li>
 *   <li>CPF com máscara: {@code 123.456.789-09};</li>
 *   <li>data no formato brasileiro: {@code dd/MM/yyyy};</li>
 *   <li>telefone formatado: {@code (62) 99999-0000};</li>
 *   <li>situação como booleano {@code ativo}.</li>
 * </ul>
 */
@DatabaseTable(tableName = "clientes")
public class Cliente {

    @DatabaseField(generatedId = true)
    private Integer id;

    @DatabaseField(canBeNull = false)
    private String nomeCompleto;

    @DatabaseField(index = true)
    private String cpf;

    @DatabaseField
    private String dataNascimento;

    @DatabaseField
    private String email;

    @DatabaseField
    private String telefone;

    @DatabaseField
    private boolean ativo = true;

    /** Relacionamento 1:N com Pedido (específico do Sistema de Vendas; não é integrado). */
    @ForeignCollectionField(eager = false)
    private ForeignCollection<Pedido> pedidos;

    public Cliente() {
        // exigido pelo ORMLite
    }

    public Cliente(String nomeCompleto, String cpf, String dataNascimento, String email, String telefone) {
        this.nomeCompleto = nomeCompleto;
        this.cpf = cpf;
        this.dataNascimento = dataNascimento;
        this.email = email;
        this.telefone = telefone;
    }

    /**
     * Copia apenas os dados cadastrais compartilhados com outros sistemas,
     * preservando o que é exclusivo do Sistema de Vendas (id, pedidos).
     */
    public void copiarDadosCadastrais(Cliente outro) {
        this.nomeCompleto = outro.nomeCompleto;
        this.cpf = outro.cpf;
        this.dataNascimento = outro.dataNascimento;
        this.email = outro.email;
        this.telefone = outro.telefone;
        this.ativo = outro.ativo;
    }

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }

    public String getNomeCompleto() { return nomeCompleto; }
    public void setNomeCompleto(String nomeCompleto) { this.nomeCompleto = nomeCompleto; }

    public String getCpf() { return cpf; }
    public void setCpf(String cpf) { this.cpf = cpf; }

    public String getDataNascimento() { return dataNascimento; }
    public void setDataNascimento(String dataNascimento) { this.dataNascimento = dataNascimento; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getTelefone() { return telefone; }
    public void setTelefone(String telefone) { this.telefone = telefone; }

    public boolean isAtivo() { return ativo; }
    public void setAtivo(boolean ativo) { this.ativo = ativo; }

    @JsonIgnore
    public ForeignCollection<Pedido> getPedidos() { return pedidos; }

    @Override
    public String toString() {
        return String.format("Cliente{id=%d, nome='%s', cpf=%s, nascimento=%s, email=%s, telefone=%s, ativo=%s}",
                id, nomeCompleto, cpf, dataNascimento, email, telefone, ativo);
    }
}
