package br.ufg.inf.vendas.persistencia;

import br.ufg.inf.vendas.modelo.Cliente;
import br.ufg.inf.vendas.modelo.Pedido;
import com.j256.ormlite.jdbc.JdbcConnectionSource;
import com.j256.ormlite.support.ConnectionSource;
import com.j256.ormlite.table.TableUtils;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;

/** Conexão com o arquivo SQLite do Sistema de Vendas e criação do esquema. */
public class BancoDeDados implements AutoCloseable {

    private final JdbcConnectionSource conexao;
    private final Path arquivo;

    public BancoDeDados(String caminhoArquivo) {
        this.arquivo = Path.of(caminhoArquivo).toAbsolutePath();
        try {
            if (arquivo.getParent() != null) {
                Files.createDirectories(arquivo.getParent());
            }
            // busy_timeout: o integrador e a aplicação de vendas podem acessar o mesmo arquivo
            this.conexao = new JdbcConnectionSource("jdbc:sqlite:" + arquivo + "?busy_timeout=5000");
            TableUtils.createTableIfNotExists(conexao, Cliente.class);
            TableUtils.createTableIfNotExists(conexao, Pedido.class);
        } catch (SQLException e) {
            throw new ErroPersistencia("Não foi possível abrir o banco " + arquivo, e);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public ConnectionSource getConexao() {
        return conexao;
    }

    public Path getArquivo() {
        return arquivo;
    }

    @Override
    public void close() {
        try {
            conexao.close();
        } catch (Exception e) {
            throw new ErroPersistencia("Erro ao fechar " + arquivo, e);
        }
    }
}
