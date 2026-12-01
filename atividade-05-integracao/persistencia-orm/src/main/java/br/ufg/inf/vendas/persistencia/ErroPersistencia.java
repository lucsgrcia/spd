package br.ufg.inf.vendas.persistencia;

/** Erro não verificado da camada de persistência relacional. */
public class ErroPersistencia extends RuntimeException {
    public ErroPersistencia(String mensagem, Throwable causa) {
        super(mensagem, causa);
    }
}
