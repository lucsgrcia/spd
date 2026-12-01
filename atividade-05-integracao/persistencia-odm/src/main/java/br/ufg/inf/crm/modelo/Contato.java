package br.ufg.inf.crm.modelo;

import dev.morphia.annotations.Entity;
import dev.morphia.annotations.Id;
import dev.morphia.annotations.Indexed;
import org.bson.types.ObjectId;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Contato do Sistema de CRM, mapeado para a coleção {@code contatos} do MongoDB.
 *
 * <p>Convenções próprias deste sistema (que o integrador precisa traduzir):</p>
 * <ul>
 *   <li>id {@link ObjectId} (hash hexadecimal de 24 caracteres);</li>
 *   <li>nome como subdocumento embutido {@code {primeiro, sobrenome}};</li>
 *   <li>CPF só com dígitos no campo {@code documento};</li>
 *   <li>nascimento como data ISO ({@link LocalDate});</li>
 *   <li>vários e-mails e telefones em arrays; o primeiro é o principal; telefone em E.164 (+5562...);</li>
 *   <li>situação como enum {@link StatusContato};</li>
 *   <li>histórico de interações embutido (exclusivo do CRM, não é integrado).</li>
 * </ul>
 */
@Entity(value = "contatos", useDiscriminator = false)
public class Contato {

    @Id
    private ObjectId id;

    private Nome nome;

    @Indexed
    private String documento;

    private LocalDate nascimento;

    private List<String> emails = new ArrayList<>();

    private List<String> telefones = new ArrayList<>();

    private StatusContato status = StatusContato.ATIVO;

    private List<Interacao> interacoes = new ArrayList<>();

    public Contato() {
        // exigido pelo Morphia
    }

    public Contato(Nome nome, String documento, LocalDate nascimento, String email, String telefone) {
        this.nome = nome;
        this.documento = documento;
        this.nascimento = nascimento;
        definirEmailPrincipal(email);
        definirTelefonePrincipal(telefone);
    }

    /**
     * Copia apenas os dados cadastrais compartilhados, preservando o que é exclusivo
     * do CRM: e-mails/telefones secundários e o histórico de interações.
     */
    public void copiarDadosCadastrais(Contato outro) {
        this.nome = outro.nome;
        this.documento = outro.documento;
        this.nascimento = outro.nascimento;
        this.status = outro.status;
        definirEmailPrincipal(outro.emailPrincipal());
        definirTelefonePrincipal(outro.telefonePrincipal());
    }

    public String emailPrincipal() {
        return emails.isEmpty() ? null : emails.get(0);
    }

    public String telefonePrincipal() {
        return telefones.isEmpty() ? null : telefones.get(0);
    }

    /** Substitui o item principal (posição 0), mantendo os secundários. */
    public void definirEmailPrincipal(String email) {
        substituirPrincipal(emails, email);
    }

    public void definirTelefonePrincipal(String telefone) {
        substituirPrincipal(telefones, telefone);
    }

    private static void substituirPrincipal(List<String> lista, String valor) {
        if (valor == null || valor.isBlank()) {
            return;
        }
        lista.remove(valor);
        if (lista.isEmpty()) {
            lista.add(valor);
        } else {
            lista.set(0, valor);
        }
    }

    public ObjectId getId() { return id; }
    public void setId(ObjectId id) { this.id = id; }

    public Nome getNome() { return nome; }
    public void setNome(Nome nome) { this.nome = nome; }

    public String getDocumento() { return documento; }
    public void setDocumento(String documento) { this.documento = documento; }

    public LocalDate getNascimento() { return nascimento; }
    public void setNascimento(LocalDate nascimento) { this.nascimento = nascimento; }

    public List<String> getEmails() { return emails; }
    public void setEmails(List<String> emails) { this.emails = emails; }

    public List<String> getTelefones() { return telefones; }
    public void setTelefones(List<String> telefones) { this.telefones = telefones; }

    public StatusContato getStatus() { return status; }
    public void setStatus(StatusContato status) { this.status = status; }

    public List<Interacao> getInteracoes() { return interacoes; }
    public void setInteracoes(List<Interacao> interacoes) { this.interacoes = interacoes; }

    @Override
    public String toString() {
        return String.format("Contato{id=%s, nome=%s, documento=%s, nascimento=%s, emails=%s, telefones=%s, status=%s, interacoes=%d}",
                id, nome, documento, nascimento, emails, telefones, status, interacoes.size());
    }
}
