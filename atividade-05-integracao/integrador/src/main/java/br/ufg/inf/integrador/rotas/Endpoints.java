package br.ufg.inf.integrador.rotas;

import br.ufg.inf.comum.Sistema;

/** Endpoints internos (canais de mensagem) do integrador. */
public final class Endpoints {

    /** Fila em memória alimentada pelo assinante Redis (desacopla a thread do Lettuce). */
    public static final String ENTRADA_REDIS = "seda:eventos-recebidos";
    public static final String RECEPCAO = "direct:recepcao";
    public static final String DEDUPLICACAO = "direct:deduplicacao";
    public static final String ROTEADOR = "direct:roteador";
    public static final String DEAD_LETTER = "direct:dead-letter";

    private Endpoints() {
    }

    public static String nomeFluxo(Sistema origem) {
        return origem.name().toLowerCase() + "-para-" + origem.outro().name().toLowerCase();
    }

    public static String fluxo(Sistema origem) {
        return "direct:" + nomeFluxo(origem);
    }

    public static String upsert(Sistema origem) {
        return "direct:" + nomeFluxo(origem) + "-upsert";
    }

    public static String exclusao(Sistema origem) {
        return "direct:" + nomeFluxo(origem) + "-exclusao";
    }
}
