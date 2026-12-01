package br.ufg.inf.integrador;

import br.ufg.inf.crm.SistemaCrm;
import br.ufg.inf.integrador.adaptadores.AdaptadorCrm;
import br.ufg.inf.integrador.adaptadores.AdaptadorDestino;
import br.ufg.inf.integrador.adaptadores.AdaptadorVendas;
import br.ufg.inf.integrador.canonico.ArmazemCanonico;
import br.ufg.inf.integrador.dlq.DestinoDeadLetter;
import br.ufg.inf.integrador.redis.AssinanteRedis;
import br.ufg.inf.integrador.rotas.Endpoints;
import br.ufg.inf.integrador.rotas.RotasIntegracao;
import br.ufg.inf.vendas.SistemaVendas;
import org.apache.camel.CamelContext;
import org.apache.camel.ProducerTemplate;
import org.apache.camel.impl.DefaultCamelContext;

/**
 * Monta e liga as peças do integrador: camadas de persistência dos dois sistemas
 * (sem publicador, para não gerar eco), armazenamento canônico, contexto Camel com
 * as rotas e, opcionalmente, o assinante do canal Redis.
 */
public class Integrador implements AutoCloseable {

    private final ConfiguracaoIntegrador config;
    private final DestinoDeadLetter deadLetter;

    private SistemaVendas vendas;
    private SistemaCrm crm;
    private ArmazemCanonico armazem;
    private CamelContext camel;
    private ProducerTemplate producer;
    private AssinanteRedis assinante;

    public Integrador(ConfiguracaoIntegrador config, DestinoDeadLetter deadLetter) {
        this.config = config;
        this.deadLetter = deadLetter;
    }

    public Integrador iniciar() throws Exception {
        return iniciar(250);
    }

    public Integrador iniciar(long atrasoReentregaMs) throws Exception {
        vendas = new SistemaVendas(config.arquivoVendas(), null);
        crm = new SistemaCrm(config.mongoUrl(), config.mongoBanco(), null);
        armazem = new ArmazemCanonico(config.arquivoIntegrador());
        return iniciarCamel(new AdaptadorVendas(vendas), new AdaptadorCrm(crm.contatos()), atrasoReentregaMs);
    }

    /** Variante usada nos testes para injetar adaptadores que simulam falhas. */
    Integrador iniciarCom(ArmazemCanonico armazem, AdaptadorDestino vendas, AdaptadorDestino crm,
                          long atrasoReentregaMs) throws Exception {
        this.armazem = armazem;
        return iniciarCamel(vendas, crm, atrasoReentregaMs);
    }

    private Integrador iniciarCamel(AdaptadorDestino adaptadorVendas, AdaptadorDestino adaptadorCrm,
                                    long atrasoReentregaMs) throws Exception {
        camel = new DefaultCamelContext();
        camel.getCamelContextExtension().setName("integrador");
        camel.addRoutes(new RotasIntegracao(armazem, adaptadorVendas, adaptadorCrm, deadLetter)
                .comAtrasoReentrega(atrasoReentregaMs));
        camel.start();
        producer = camel.createProducerTemplate();

        if (config.redisUrl() != null) {
            assinante = new AssinanteRedis(config.redisUrl(), config.canal(), producer);
            assinante.iniciar();
        }
        return this;
    }

    /** Entrega uma mensagem (JSON de EventoCrud) diretamente às rotas, sem passar pelo Redis. */
    public void enviar(String eventoJson) {
        producer.sendBody(Endpoints.RECEPCAO, eventoJson);
    }

    public ArmazemCanonico armazem() {
        return armazem;
    }

    public CamelContext camel() {
        return camel;
    }

    @Override
    public void close() {
        try {
            if (assinante != null) {
                assinante.close();
            }
            if (camel != null) {
                camel.close();
            }
        } catch (Exception e) {
            throw new IllegalStateException(e);
        } finally {
            if (armazem != null) {
                armazem.close();
            }
            if (crm != null) {
                crm.close();
            }
            if (vendas != null) {
                vendas.close();
            }
        }
    }
}
