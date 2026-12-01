package br.ufg.inf.integrador.rotas;

/** Nomes dos cabeçalhos (headers) e propriedades do Exchange usados nas rotas. */
public final class Cabecalhos {

    public static final String ID_EVENTO = "idEvento";
    public static final String ORIGEM = "origem";
    public static final String DESTINO = "destino";
    public static final String ENTIDADE = "entidade";
    public static final String OPERACAO = "operacao";
    public static final String ID_ORIGEM = "idOrigem";
    public static final String ID_CANONICO = "idCanonico";
    public static final String ID_DESTINO = "idDestino";
    public static final String SEM_ALTERACAO = "semAlteracao";

    /** Propriedades do Exchange (não trafegam como cabeçalho). */
    public static final String PROP_CANONICO = "clienteCanonico";
    public static final String PROP_MAPEAMENTO = "mapeamentoId";

    private Cabecalhos() {
    }
}
