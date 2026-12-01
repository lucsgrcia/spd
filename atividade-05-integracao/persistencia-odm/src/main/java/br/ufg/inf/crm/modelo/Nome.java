package br.ufg.inf.crm.modelo;

import dev.morphia.annotations.Entity;

import java.util.Objects;

/** Subdocumento embutido: {@code "nome": {"primeiro": "...", "sobrenome": "..."}}. */
@Entity(useDiscriminator = false)
public class Nome {

    private String primeiro;
    private String sobrenome;

    public Nome() {
    }

    public Nome(String primeiro, String sobrenome) {
        this.primeiro = primeiro;
        this.sobrenome = sobrenome;
    }

    public String getPrimeiro() { return primeiro; }
    public void setPrimeiro(String primeiro) { this.primeiro = primeiro; }

    public String getSobrenome() { return sobrenome; }
    public void setSobrenome(String sobrenome) { this.sobrenome = sobrenome; }

    @Override
    public boolean equals(Object o) {
        return o instanceof Nome n && Objects.equals(primeiro, n.primeiro) && Objects.equals(sobrenome, n.sobrenome);
    }

    @Override
    public int hashCode() {
        return Objects.hash(primeiro, sobrenome);
    }

    @Override
    public String toString() {
        return primeiro + " / " + sobrenome;
    }
}
