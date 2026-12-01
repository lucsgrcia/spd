package br.ufg.inf.crm.persistencia;

import br.ufg.inf.comum.EventoCrud;
import br.ufg.inf.comum.Json;
import br.ufg.inf.comum.Operacao;
import br.ufg.inf.comum.PublicadorEventos;
import br.ufg.inf.comum.Sistema;
import br.ufg.inf.crm.modelo.Contato;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import dev.morphia.Datastore;
import dev.morphia.query.filters.Filters;
import org.bson.types.ObjectId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Optional;

/**
 * Repositório de contatos sobre o Datastore do Morphia. Assim como no Módulo 1,
 * toda escrita bem-sucedida gera uma Mensagem de Evento no canal Pub/Sub.
 */
public class RepositorioContatos {

    private static final Logger log = LoggerFactory.getLogger(RepositorioContatos.class);

    /** ObjectId vira a string hexadecimal no JSON do evento. */
    private static final ObjectMapper JSON = Json.novoMapper()
            .registerModule(new SimpleModule().addSerializer(ObjectId.class, ToStringSerializer.instance));

    private final Datastore datastore;
    private final PublicadorEventos publicador;

    /**
     * @param publicador destino dos eventos; {@code null} desativa a publicação
     *                   (usado pelo integrador para não gerar eco).
     */
    public RepositorioContatos(ConexaoMongo conexao, PublicadorEventos publicador) {
        this.datastore = conexao.datastore();
        this.publicador = publicador;
    }

    public Contato criar(Contato contato) {
        datastore.save(contato);
        publicar(Operacao.CREATE, contato);
        return contato;
    }

    public Contato atualizar(Contato contato) {
        if (contato.getId() == null) {
            throw new IllegalArgumentException("contato sem id não pode ser atualizado");
        }
        datastore.save(contato);
        publicar(Operacao.UPDATE, contato);
        return contato;
    }

    public void excluir(Contato contato) {
        datastore.find(Contato.class).filter(Filters.eq("_id", contato.getId())).delete();
        publicar(Operacao.DELETE, contato);
    }

    public Optional<Contato> buscarPorId(String id) {
        if (id == null || !ObjectId.isValid(id)) {
            return Optional.empty();
        }
        return Optional.ofNullable(
                datastore.find(Contato.class).filter(Filters.eq("_id", new ObjectId(id))).first());
    }

    public List<Contato> buscarPorDocumento(String documento) {
        return datastore.find(Contato.class).filter(Filters.eq("documento", documento)).iterator().toList();
    }

    public List<Contato> listarTodos() {
        return datastore.find(Contato.class).iterator().toList();
    }

    public static String paraJson(Contato contato) {
        try {
            return JSON.writeValueAsString(contato);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private void publicar(Operacao operacao, Contato contato) {
        if (publicador == null) {
            return;
        }
        try {
            publicador.publicar(EventoCrud.novo(Sistema.CRM, "Contato", operacao,
                    contato.getId().toHexString(), JSON.valueToTree(contato)));
        } catch (Exception e) {
            log.error("Falha ao publicar {} de {}: {}", operacao, contato, e.getMessage());
        }
    }
}
