package br.ufg.inf.integrador.canonico;

import br.ufg.inf.comum.Sistema;
import com.j256.ormlite.dao.Dao;
import com.j256.ormlite.dao.DaoManager;
import com.j256.ormlite.jdbc.JdbcConnectionSource;
import com.j256.ormlite.misc.TransactionManager;
import com.j256.ormlite.table.TableUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * Armazenamento próprio do integrador (SQLite {@code integrador.db}): guarda a última
 * versão canônica de cada cliente e o mapeamento de identificadores entre os sistemas.
 */
public class ArmazemCanonico implements AutoCloseable {

    private final JdbcConnectionSource conexao;
    private final Dao<ClienteCanonico, String> canonicos;
    private final Dao<MapeamentoId, String> mapeamentos;

    public ArmazemCanonico(String arquivo) {
        try {
            Path caminho = Path.of(arquivo).toAbsolutePath();
            if (caminho.getParent() != null) {
                Files.createDirectories(caminho.getParent());
            }
            conexao = new JdbcConnectionSource("jdbc:sqlite:" + caminho + "?busy_timeout=5000");
            TableUtils.createTableIfNotExists(conexao, ClienteCanonico.class);
            TableUtils.createTableIfNotExists(conexao, MapeamentoId.class);
            canonicos = DaoManager.createDao(conexao, ClienteCanonico.class);
            mapeamentos = DaoManager.createDao(conexao, MapeamentoId.class);
        } catch (Exception e) {
            throw new IllegalStateException("Não foi possível abrir o armazenamento canônico " + arquivo, e);
        }
    }

    public Optional<MapeamentoId> mapeamentoPorIdLocal(Sistema sistema, String idLocal) {
        try {
            return mapeamentos.queryForEq(MapeamentoId.coluna(sistema), idLocal).stream().findFirst();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public Optional<MapeamentoId> mapeamento(String idCanonico) {
        try {
            return Optional.ofNullable(mapeamentos.queryForId(idCanonico));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public Optional<ClienteCanonico> canonico(String idCanonico) {
        try {
            return Optional.ofNullable(canonicos.queryForId(idCanonico));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Grava o canônico e o mapeamento na mesma transação. */
    public void salvar(ClienteCanonico canonico, MapeamentoId mapeamento) {
        try {
            TransactionManager.callInTransaction(conexao, () -> {
                canonicos.createOrUpdate(canonico);
                mapeamentos.createOrUpdate(mapeamento);
                return null;
            });
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao salvar " + canonico, e);
        }
    }

    public void excluir(String idCanonico) {
        try {
            TransactionManager.callInTransaction(conexao, () -> {
                canonicos.deleteById(idCanonico);
                mapeamentos.deleteById(idCanonico);
                return null;
            });
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao excluir canônico " + idCanonico, e);
        }
    }

    public List<ClienteCanonico> listarCanonicos() {
        try {
            return canonicos.queryForAll();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public List<MapeamentoId> listarMapeamentos() {
        try {
            return mapeamentos.queryForAll();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void close() {
        try {
            conexao.close();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
