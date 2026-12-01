package br.ufg.inf.crm.modelo;

import dev.morphia.annotations.Entity;

import java.time.LocalDateTime;

/** Registro de relacionamento com o contato (subdocumento embutido, exclusivo do CRM). */
@Entity(useDiscriminator = false)
public class Interacao {

    private LocalDateTime quando;
    private String canal;
    private String descricao;

    public Interacao() {
    }

    public Interacao(String canal, String descricao) {
        this.quando = LocalDateTime.now().withNano(0);
        this.canal = canal;
        this.descricao = descricao;
    }

    public LocalDateTime getQuando() { return quando; }
    public String getCanal() { return canal; }
    public String getDescricao() { return descricao; }

    @Override
    public String toString() {
        return quando + " [" + canal + "] " + descricao;
    }
}
