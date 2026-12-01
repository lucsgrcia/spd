package br.ufg.inf.integrador.tradutores;

import br.ufg.inf.integrador.processadores.DadosInvalidosException;
import com.fasterxml.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;

/**
 * Regras de conversão de formato usadas pelos tradutores (Message Translator).
 * Cada método converte entre a representação de um sistema e a canônica.
 */
public final class Normalizacao {

    private static final DateTimeFormatter DATA_BR = DateTimeFormatter.ofPattern("dd/MM/uuuu")
            .withResolverStyle(ResolverStyle.STRICT); // rejeita 31/02 em vez de "corrigir"

    private Normalizacao() {
    }

    // ---------- leitura de JSON ----------

    public static String texto(JsonNode no, String campo) {
        JsonNode valor = no == null ? null : no.get(campo);
        return (valor == null || valor.isNull()) ? null : valor.asText();
    }

    public static String primeiroDoArray(JsonNode no, String campo) {
        JsonNode array = no == null ? null : no.get(campo);
        return (array == null || !array.isArray() || array.isEmpty()) ? null : array.get(0).asText();
    }

    // ---------- nome ----------

    /** "Maria Clara  Souza" -> ["Maria", "Clara Souza"]. */
    public static String[] separarNome(String nomeCompleto) {
        if (nomeCompleto == null || nomeCompleto.isBlank()) {
            throw new DadosInvalidosException("nome é obrigatório");
        }
        String[] partes = nomeCompleto.trim().replaceAll("\\s+", " ").split(" ", 2);
        return new String[]{partes[0], partes.length > 1 ? partes[1] : ""};
    }

    /** ["Maria", "Clara Souza"] -> "Maria Clara Souza". */
    public static String juntarNome(String prenome, String sobrenome) {
        String nome = ((prenome == null ? "" : prenome) + " " + (sobrenome == null ? "" : sobrenome)).trim();
        if (nome.isEmpty()) {
            throw new DadosInvalidosException("nome é obrigatório");
        }
        return nome;
    }

    // ---------- CPF ----------

    /** "529.982.247-25" ou "52998224725" -> "52998224725". */
    public static String cpfCanonico(String cpf) {
        String digitos = somenteDigitos(cpf);
        if (digitos == null || digitos.length() != 11) {
            throw new DadosInvalidosException("CPF inválido: " + cpf);
        }
        return digitos;
    }

    /** "52998224725" -> "529.982.247-25". */
    public static String cpfComMascara(String cpf) {
        String d = cpfCanonico(cpf);
        return d.substring(0, 3) + "." + d.substring(3, 6) + "." + d.substring(6, 9) + "-" + d.substring(9);
    }

    // ---------- data ----------

    /** "15/03/1990" -> "1990-03-15". */
    public static String dataBrParaIso(String data) {
        if (data == null || data.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(data.trim(), DATA_BR).toString();
        } catch (DateTimeParseException e) {
            throw new DadosInvalidosException("data inválida (esperado dd/MM/aaaa): " + data);
        }
    }

    /** "1990-03-15" -> "15/03/1990". */
    public static String dataIsoParaBr(String iso) {
        return iso == null ? null : LocalDate.parse(validarIso(iso)).format(DATA_BR);
    }

    public static String validarIso(String iso) {
        if (iso == null || iso.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(iso.trim()).toString();
        } catch (DateTimeParseException e) {
            throw new DadosInvalidosException("data inválida (esperado aaaa-MM-dd): " + iso);
        }
    }

    // ---------- telefone ----------

    /** "(62) 99876-5432" -> "+5562998765432"; "+55 62 3201-1234" -> "+556232011234". */
    public static String telefoneParaE164(String telefone) {
        String d = somenteDigitos(telefone);
        if (d == null || d.isEmpty()) {
            return null;
        }
        if (d.startsWith("55") && (d.length() == 12 || d.length() == 13)) {
            return "+" + d;
        }
        if (d.length() == 10 || d.length() == 11) {
            return "+55" + d;
        }
        throw new DadosInvalidosException("telefone inválido: " + telefone);
    }

    /** "+5562998765432" -> "(62) 99876-5432"; "+556232011234" -> "(62) 3201-1234". */
    public static String telefoneE164ParaNacional(String e164) {
        String d = somenteDigitos(e164);
        if (d == null || d.isEmpty()) {
            return null;
        }
        if (d.startsWith("55") && (d.length() == 12 || d.length() == 13)) {
            d = d.substring(2);
        }
        if (d.length() == 11) {
            return "(" + d.substring(0, 2) + ") " + d.substring(2, 7) + "-" + d.substring(7);
        }
        if (d.length() == 10) {
            return "(" + d.substring(0, 2) + ") " + d.substring(2, 6) + "-" + d.substring(6);
        }
        throw new DadosInvalidosException("telefone inválido: " + e164);
    }

    // ---------- outros ----------

    public static String email(String email) {
        return (email == null || email.isBlank()) ? null : email.trim().toLowerCase();
    }

    private static String somenteDigitos(String valor) {
        return valor == null ? null : valor.replaceAll("\\D", "");
    }
}
