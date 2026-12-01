package br.ufg.inf.integrador;

import br.ufg.inf.comum.CanaisRedis;
import br.ufg.inf.comum.Configuracao;

/**
 * Parâmetros do integrador.
 *
 * @param redisUrl          URL do Redis; {@code null} desliga a assinatura (modo de teste)
 * @param canal             canal Pub/Sub assinado
 * @param mongoUrl          MongoDB do Sistema de CRM
 * @param mongoBanco        banco do CRM
 * @param arquivoVendas     arquivo SQLite do Sistema de Vendas
 * @param arquivoIntegrador arquivo SQLite com o modelo canônico e o mapeamento de ids
 */
public record ConfiguracaoIntegrador(String redisUrl, String canal, String mongoUrl, String mongoBanco,
                                     String arquivoVendas, String arquivoIntegrador) {

    public static ConfiguracaoIntegrador doAmbiente() {
        return new ConfiguracaoIntegrador(
                Configuracao.redisUrl(),
                CanaisRedis.EVENTOS,
                Configuracao.mongoUrl(),
                Configuracao.mongoBanco(),
                Configuracao.arquivoVendas(),
                Configuracao.arquivoIntegrador());
    }
}
