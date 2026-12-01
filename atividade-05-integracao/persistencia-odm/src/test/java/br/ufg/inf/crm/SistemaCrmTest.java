package br.ufg.inf.crm;

import br.ufg.inf.comum.EventoCrud;
import br.ufg.inf.comum.Operacao;
import br.ufg.inf.comum.Sistema;
import br.ufg.inf.crm.modelo.Contato;
import br.ufg.inf.crm.modelo.Interacao;
import br.ufg.inf.crm.modelo.Nome;
import br.ufg.inf.crm.modelo.StatusContato;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Testes da camada ODM: CRUD no MongoDB via Morphia e publicação dos eventos. */
class SistemaCrmTest {

    private final List<EventoCrud> eventos = new ArrayList<>();
    private SistemaCrm crm;

    @BeforeEach
    void abrir() {
        // banco novo por teste: isolamento sem precisar limpar coleções
        crm = new SistemaCrm(MongoEmbarcado.url(), "crm_teste_" + UUID.randomUUID().toString().substring(0, 8), eventos::add);
    }

    @AfterEach
    void fechar() {
        crm.close();
    }

    private Contato novaAna() {
        return new Contato(new Nome("Ana", "Beatriz Rocha"), "39053344705", LocalDate.of(1992, 11, 20),
                "ana@exemplo.com", "+5562988887777");
    }

    @Test
    void criarGravaDocumentoComSubdocumentosEArrays() {
        Contato c = crm.contatos().criar(novaAna());

        assertNotNull(c.getId(), "ObjectId gerado pelo MongoDB/Morphia");
        Contato lido = crm.contatos().buscarPorId(c.getId().toHexString()).orElseThrow();
        assertEquals(new Nome("Ana", "Beatriz Rocha"), lido.getNome());
        assertEquals(LocalDate.of(1992, 11, 20), lido.getNascimento());
        assertEquals(List.of("ana@exemplo.com"), lido.getEmails());
        assertEquals(StatusContato.ATIVO, lido.getStatus());
    }

    @Test
    void eventoCreateLevaOFormatoNativoDoCrm() {
        Contato c = crm.contatos().criar(novaAna());

        EventoCrud e = eventos.get(0);
        assertEquals(Sistema.CRM, e.getOrigem());
        assertEquals("Contato", e.getEntidade());
        assertEquals(Operacao.CREATE, e.getOperacao());
        assertEquals(c.getId().toHexString(), e.getIdOrigem());

        JsonNode d = e.getDados();
        assertEquals(c.getId().toHexString(), d.get("id").asText(), "ObjectId serializado como hex");
        assertEquals("Ana", d.get("nome").get("primeiro").asText());
        assertEquals("1992-11-20", d.get("nascimento").asText());
        assertEquals("+5562988887777", d.get("telefones").get(0).asText());
    }

    @Test
    void atualizarPreservaInteracoesEContatosSecundarios() {
        Contato c = crm.contatos().criar(novaAna());
        c.getEmails().add("ana.trabalho@empresa.com");
        c.getInteracoes().add(new Interacao("WHATSAPP", "Pediu orçamento"));
        crm.contatos().atualizar(c);

        Contato copia = new Contato(new Nome("Ana", "Beatriz Rocha Lima"), "39053344705",
                LocalDate.of(1992, 11, 20), "ana.lima@exemplo.com", "+5562988887777");
        copia.setStatus(StatusContato.INATIVO);
        c.copiarDadosCadastrais(copia);
        crm.contatos().atualizar(c);

        Contato lido = crm.contatos().buscarPorId(c.getId().toHexString()).orElseThrow();
        assertEquals("Beatriz Rocha Lima", lido.getNome().getSobrenome());
        assertEquals(List.of("ana.lima@exemplo.com", "ana.trabalho@empresa.com"), lido.getEmails());
        assertEquals(1, lido.getInteracoes().size());
        assertEquals(StatusContato.INATIVO, lido.getStatus());
        assertEquals(Operacao.UPDATE, eventos.get(eventos.size() - 1).getOperacao());
    }

    @Test
    void excluirRemoveDocumentoEPublicaDelete() {
        Contato c = crm.contatos().criar(novaAna());
        crm.contatos().excluir(c);

        assertTrue(crm.contatos().buscarPorId(c.getId().toHexString()).isEmpty());
        assertTrue(crm.contatos().listarTodos().isEmpty());
        assertEquals(Operacao.DELETE, eventos.get(1).getOperacao());
    }

    @Test
    void buscaPorDocumentoEIdInvalido() {
        crm.contatos().criar(novaAna());
        assertEquals(1, crm.contatos().buscarPorDocumento("39053344705").size());
        assertTrue(crm.contatos().buscarPorId("nao-e-objectid").isEmpty());
    }

    @Test
    void appDeLinhaDeComandoExecutaCrud() {
        CrmApp.executar(crm, new String[]{"criar-contato", "Ana", "Beatriz Rocha", "39053344705",
                "1992-11-20", "ana@exemplo.com", "+5562988887777"});
        String id = crm.contatos().listarTodos().get(0).getId().toHexString();
        CrmApp.executar(crm, new String[]{"registrar-interacao", id, "EMAIL", "Enviada proposta"});
        CrmApp.executar(crm, new String[]{"atualizar-contato", id, "status=inativo"});
        Contato lido = crm.contatos().buscarPorId(id).orElseThrow();
        assertEquals(StatusContato.INATIVO, lido.getStatus());
        assertEquals(1, lido.getInteracoes().size());
    }
}
