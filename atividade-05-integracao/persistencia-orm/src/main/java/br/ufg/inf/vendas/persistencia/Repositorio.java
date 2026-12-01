package br.ufg.inf.vendas.persistencia;

import br.ufg.inf.comum.EventoCrud;
import br.ufg.inf.comum.Json;
import br.ufg.inf.comum.Operacao;
import br.ufg.inf.comum.PublicadorEventos;
import br.ufg.inf.comum.Sistema;
import com.fasterxml.jackson.databind.JsonNode;
import com.j256.ormlite.dao.Dao;
import com.j256.ormlite.dao.DaoManager;
import com.j256.ormlite.support.ConnectionSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/**
 * Repositório genérico (padrão Repository) sobre um DAO do ORMLite.
 *
 * <p>Toda escrita bem-sucedida gera uma Mensagem de Evento publicada no canal
 * Pub/Sub. A publicação ocorre <b>depois</b> da gravação local, então o evento
 * sempre reflete um estado que de fato existe no banco relacional.</p>
 *
 * @param <T>  entidade mapeada
 * @param <ID> tipo da chave primária
 */
public class Repositorio<T, ID> {

    private static final Logger log = LoggerFactory.getLogger(Repositorio.class);

    private final Dao<T, ID> dao;
    private final Class<T> classe;
    private final PublicadorEventos publicador;

    /**
     * @param publicador destino dos eventos; {@code null} desativa a publicação
     *                   (usado pelo integrador para não gerar eco).
     */
    public Repositorio(ConnectionSource conexao, Class<T> classe, PublicadorEventos publicador) {
        try {
            this.dao = DaoManager.createDao(conexao, classe);
        } catch (SQLException e) {
            throw new ErroPersistencia("Não foi possível criar o DAO de " + classe.getSimpleName(), e);
        }
        this.classe = classe;
        this.publicador = publicador;
    }

    public T criar(T entidade) {
        try {
            if (dao.create(entidade) != 1) {
                throw new SQLException("nenhuma linha inserida");
            }
        } catch (SQLException e) {
            throw new ErroPersistencia("Erro ao criar " + entidade, e);
        }
        publicar(Operacao.CREATE, entidade);
        return entidade;
    }

    public T atualizar(T entidade) {
        try {
            if (dao.update(entidade) != 1) {
                throw new SQLException("registro não encontrado");
            }
        } catch (SQLException e) {
            throw new ErroPersistencia("Erro ao atualizar " + entidade, e);
        }
        publicar(Operacao.UPDATE, entidade);
        return entidade;
    }

    public void excluir(T entidade) {
        try {
            dao.delete(entidade);
        } catch (SQLException e) {
            throw new ErroPersistencia("Erro ao excluir " + entidade, e);
        }
        publicar(Operacao.DELETE, entidade);
    }

    public Optional<T> buscarPorId(ID id) {
        try {
            return Optional.ofNullable(dao.queryForId(id));
        } catch (SQLException e) {
            throw new ErroPersistencia("Erro ao buscar " + classe.getSimpleName() + " " + id, e);
        }
    }

    public List<T> listarTodos() {
        try {
            return dao.queryForAll();
        } catch (SQLException e) {
            throw new ErroPersistencia("Erro ao listar " + classe.getSimpleName(), e);
        }
    }

    public List<T> buscarPorCampo(String coluna, Object valor) {
        try {
            return dao.queryForEq(coluna, valor);
        } catch (SQLException e) {
            throw new ErroPersistencia("Erro ao consultar " + classe.getSimpleName(), e);
        }
    }

    private void publicar(Operacao operacao, T entidade) {
        if (publicador == null) {
            return;
        }
        try {
            String id = String.valueOf(dao.extractId(entidade));
            JsonNode dados = Json.mapper().valueToTree(entidade);
            publicador.publicar(EventoCrud.novo(Sistema.VENDAS, classe.getSimpleName(), operacao, id, dados));
        } catch (Exception e) {
            // a gravação local já foi confirmada; a falha de publicação é apenas registrada
            log.error("Falha ao publicar {} de {}: {}", operacao, entidade, e.getMessage());
        }
    }
}
