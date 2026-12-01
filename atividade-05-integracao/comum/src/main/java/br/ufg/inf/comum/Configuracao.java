package br.ufg.inf.comum;

/**
 * Leitura de configuração: propriedade de sistema (-Dchave=valor) tem prioridade,
 * depois variável de ambiente, depois o valor padrão.
 */
public final class Configuracao {

    public static final String REDIS_URL_PADRAO = "redis://localhost:6379";
    public static final String MONGO_URL_PADRAO = "mongodb://localhost:27017";

    private Configuracao() {
    }

    public static String obter(String propriedade, String variavelAmbiente, String padrao) {
        String valor = System.getProperty(propriedade);
        if (valor == null || valor.isBlank()) {
            valor = System.getenv(variavelAmbiente);
        }
        return (valor == null || valor.isBlank()) ? padrao : valor;
    }

    public static String redisUrl() {
        return obter("redis.url", "REDIS_URL", REDIS_URL_PADRAO);
    }

    public static String mongoUrl() {
        return obter("mongo.url", "MONGO_URL", MONGO_URL_PADRAO);
    }

    public static String mongoBanco() {
        return obter("mongo.banco", "MONGO_BANCO", "crm");
    }

    public static String arquivoVendas() {
        return obter("vendas.db", "VENDAS_DB", "dados/vendas.db");
    }

    public static String arquivoIntegrador() {
        return obter("integrador.db", "INTEGRADOR_DB", "dados/integrador.db");
    }
}
