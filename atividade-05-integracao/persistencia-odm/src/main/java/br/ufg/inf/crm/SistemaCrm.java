package br.ufg.inf.crm;

import br.ufg.inf.comum.PublicadorEventos;
import br.ufg.inf.crm.persistencia.ConexaoMongo;
import br.ufg.inf.crm.persistencia.RepositorioContatos;

/** Fachada da camada de persistência do Sistema de CRM (Módulo 2). */
public class SistemaCrm implements AutoCloseable {

    private final ConexaoMongo conexao;
    private final RepositorioContatos contatos;

    /**
     * @param publicador publicador de eventos, ou {@code null} para não publicar
     */
    public SistemaCrm(String mongoUrl, String banco, PublicadorEventos publicador) {
        this.conexao = new ConexaoMongo(mongoUrl, banco);
        this.contatos = new RepositorioContatos(conexao, publicador);
    }

    public RepositorioContatos contatos() {
        return contatos;
    }

    @Override
    public void close() {
        conexao.close();
    }
}
