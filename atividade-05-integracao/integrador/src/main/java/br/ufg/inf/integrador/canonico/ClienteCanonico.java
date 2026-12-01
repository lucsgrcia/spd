package br.ufg.inf.integrador.canonico;

import com.j256.ormlite.field.DatabaseField;
import com.j256.ormlite.table.DatabaseTable;

import java.util.Objects;

/**
 * Modelo de Dados Canônico (Canonical Data Model - EIP) do cliente.
 *
 * <p>É a representação neutra que nenhum dos sistemas usa diretamente. Cada sistema
 * só precisa de um tradutor "nativo &lt;-&gt; canônico"; um terceiro sistema exigiria
 * 2 tradutores novos em vez de 2 por sistema já existente.</p>
 *
 * <p>Formatos canônicos escolhidos (padrões abertos, sem máscara):</p>
 * <ul>
 *   <li>{@code idCanonico}: UUID gerado pelo integrador;</li>
 *   <li>{@code prenome} / {@code sobrenome}: nome separado;</li>
 *   <li>{@code cpf}: 11 dígitos;</li>
 *   <li>{@code dataNascimento}: ISO-8601 (aaaa-MM-dd);</li>
 *   <li>{@code telefone}: E.164 (+5562999990000);</li>
 *   <li>{@code email}: minúsculas;</li>
 *   <li>{@code ativo}: booleano.</li>
 * </ul>
 */
@DatabaseTable(tableName = "cliente_canonico")
public class ClienteCanonico {

    @DatabaseField(id = true)
    private String idCanonico;

    @DatabaseField
    private String prenome;

    @DatabaseField
    private String sobrenome;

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

    @DatabaseField
    private String atualizadoEm;

    public ClienteCanonico() {
    }

    /** Compara apenas os dados de negócio (ignora id e carimbo de tempo). */
    public boolean mesmosDados(ClienteCanonico outro) {
        return outro != null
                && Objects.equals(prenome, outro.prenome)
                && Objects.equals(sobrenome, outro.sobrenome)
                && Objects.equals(cpf, outro.cpf)
                && Objects.equals(dataNascimento, outro.dataNascimento)
                && Objects.equals(email, outro.email)
                && Objects.equals(telefone, outro.telefone)
                && ativo == outro.ativo;
    }

    public String getIdCanonico() { return idCanonico; }
    public void setIdCanonico(String idCanonico) { this.idCanonico = idCanonico; }

    public String getPrenome() { return prenome; }
    public void setPrenome(String prenome) { this.prenome = prenome; }

    public String getSobrenome() { return sobrenome; }
    public void setSobrenome(String sobrenome) { this.sobrenome = sobrenome; }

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

    public String getAtualizadoEm() { return atualizadoEm; }
    public void setAtualizadoEm(String atualizadoEm) { this.atualizadoEm = atualizadoEm; }

    @Override
    public String toString() {
        return String.format("ClienteCanonico{idCanonico=%s, prenome='%s', sobrenome='%s', cpf=%s, dataNascimento=%s, email=%s, telefone=%s, ativo=%s}",
                idCanonico, prenome, sobrenome, cpf, dataNascimento, email, telefone, ativo);
    }
}
