package br.ufg.inf.integrador.tradutores;

import br.ufg.inf.comum.Json;
import br.ufg.inf.crm.modelo.Contato;
import br.ufg.inf.crm.modelo.Nome;
import br.ufg.inf.crm.modelo.StatusContato;
import br.ufg.inf.integrador.canonico.ClienteCanonico;
import br.ufg.inf.integrador.processadores.DadosInvalidosException;
import br.ufg.inf.vendas.modelo.Cliente;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static br.ufg.inf.integrador.tradutores.Normalizacao.*;
import static org.junit.jupiter.api.Assertions.*;

/** Testes unitários dos Message Translators e das regras de normalização. */
class TradutoresTest {

    @Test
    void normalizacoesDeFormato() {
        assertArrayEquals(new String[]{"Maria", "Clara Souza"}, separarNome("  Maria   Clara Souza "));
        assertArrayEquals(new String[]{"Cher", ""}, separarNome("Cher"));
        assertEquals("Maria Clara Souza", juntarNome("Maria", "Clara Souza"));

        assertEquals("52998224725", cpfCanonico("529.982.247-25"));
        assertEquals("529.982.247-25", cpfComMascara("52998224725"));

        assertEquals("1990-03-15", dataBrParaIso("15/03/1990"));
        assertEquals("15/03/1990", dataIsoParaBr("1990-03-15"));

        assertEquals("+5562998765432", telefoneParaE164("(62) 99876-5432"));
        assertEquals("+556232011234", telefoneParaE164("62 3201-1234"));
        assertEquals("+5562998765432", telefoneParaE164("+55 (62) 99876-5432"));
        assertEquals("(62) 99876-5432", telefoneE164ParaNacional("+5562998765432"));
        assertEquals("(62) 3201-1234", telefoneE164ParaNacional("+556232011234"));

        assertEquals("maria@exemplo.com", email("  Maria@Exemplo.COM "));
    }

    @Test
    void dadosInvalidosSaoRejeitados() {
        assertThrows(DadosInvalidosException.class, () -> cpfCanonico("123.456"));
        assertThrows(DadosInvalidosException.class, () -> dataBrParaIso("1990-03-15"));
        assertThrows(DadosInvalidosException.class, () -> dataBrParaIso("31/02/1990"));
        assertThrows(DadosInvalidosException.class, () -> telefoneParaE164("123"));
        assertThrows(DadosInvalidosException.class, () -> separarNome("   "));
    }

    @Test
    void vendasParaCanonico() {
        Cliente cliente = new Cliente("Maria Clara Souza", "529.982.247-25", "15/03/1990",
                "Maria@Exemplo.com", "(62) 99876-5432");
        cliente.setAtivo(false);
        JsonNode json = Json.mapper().valueToTree(cliente);

        ClienteCanonico c = TradutorVendasParaCanonico.traduzir(json);

        assertEquals("Maria", c.getPrenome());
        assertEquals("Clara Souza", c.getSobrenome());
        assertEquals("52998224725", c.getCpf());
        assertEquals("1990-03-15", c.getDataNascimento());
        assertEquals("maria@exemplo.com", c.getEmail());
        assertEquals("+5562998765432", c.getTelefone());
        assertFalse(c.isAtivo());
    }

    @Test
    void crmParaCanonicoUsaApenasEmailETelefonePrincipais() throws Exception {
        String json = """
                {"id":"6750f0c2a1b2c3d4e5f60718",
                 "nome":{"primeiro":"Ana","sobrenome":"Beatriz Rocha"},
                 "documento":"39053344705","nascimento":"1992-11-20",
                 "emails":["ana@exemplo.com","ana.trabalho@empresa.com"],
                 "telefones":["+5562988887777"],"status":"INATIVO",
                 "interacoes":[{"quando":"2026-12-01T10:00:00","canal":"EMAIL","descricao":"x"}]}""";

        ClienteCanonico c = TradutorCrmParaCanonico.traduzir(Json.mapper().readTree(json));

        assertEquals("Ana", c.getPrenome());
        assertEquals("Beatriz Rocha", c.getSobrenome());
        assertEquals("39053344705", c.getCpf());
        assertEquals("1992-11-20", c.getDataNascimento());
        assertEquals("ana@exemplo.com", c.getEmail());
        assertEquals("+5562988887777", c.getTelefone());
        assertFalse(c.isAtivo());
    }

    @Test
    void canonicoParaOsDoisModelos() {
        ClienteCanonico c = new ClienteCanonico();
        c.setPrenome("João Pedro");
        c.setSobrenome("Lima");
        c.setCpf("11144477735");
        c.setDataNascimento("1985-07-02");
        c.setEmail("joao@exemplo.com");
        c.setTelefone("+556232011234");
        c.setAtivo(true);

        Cliente cliente = TradutorCanonicoParaVendas.traduzir(c);
        assertEquals("João Pedro Lima", cliente.getNomeCompleto());
        assertEquals("111.444.777-35", cliente.getCpf());
        assertEquals("02/07/1985", cliente.getDataNascimento());
        assertEquals("(62) 3201-1234", cliente.getTelefone());
        assertTrue(cliente.isAtivo());

        Contato contato = TradutorCanonicoParaCrm.traduzir(c);
        assertEquals(new Nome("João Pedro", "Lima"), contato.getNome());
        assertEquals("11144477735", contato.getDocumento());
        assertEquals(LocalDate.of(1985, 7, 2), contato.getNascimento());
        assertEquals(List.of("joao@exemplo.com"), contato.getEmails());
        assertEquals(List.of("+556232011234"), contato.getTelefones());
        assertEquals(StatusContato.ATIVO, contato.getStatus());
    }

    @Test
    void idaEVoltaPeloCanonicoPreservaOsDados() {
        Cliente original = new Cliente("Maria Clara Souza", "529.982.247-25", "15/03/1990",
                "maria@exemplo.com", "(62) 99876-5432");
        ClienteCanonico canonico = TradutorVendasParaCanonico.traduzir(Json.mapper().valueToTree(original));
        Cliente volta = TradutorCanonicoParaVendas.traduzir(canonico);

        assertEquals(original.getNomeCompleto(), volta.getNomeCompleto());
        assertEquals(original.getCpf(), volta.getCpf());
        assertEquals(original.getDataNascimento(), volta.getDataNascimento());
        assertEquals(original.getTelefone(), volta.getTelefone());
    }
}
