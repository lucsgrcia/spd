package br.ufg.inf.integrador.rotas;

import br.ufg.inf.comum.Operacao;
import br.ufg.inf.comum.Sistema;
import br.ufg.inf.integrador.adaptadores.AdaptadorDestino;
import br.ufg.inf.integrador.canonico.ArmazemCanonico;
import br.ufg.inf.integrador.dlq.DestinoDeadLetter;
import br.ufg.inf.integrador.processadores.DadosInvalidosException;
import br.ufg.inf.integrador.processadores.DesserializadorEvento;
import br.ufg.inf.integrador.processadores.ProcessadorDeadLetter;
import br.ufg.inf.integrador.processadores.ProcessadorExclusao;
import br.ufg.inf.integrador.processadores.RegistradorSincronizacao;
import br.ufg.inf.integrador.processadores.ResolvedorCanonico;
import br.ufg.inf.integrador.tradutores.TradutorCanonicoParaCrm;
import br.ufg.inf.integrador.tradutores.TradutorCanonicoParaVendas;
import br.ufg.inf.integrador.tradutores.TradutorCrmParaCanonico;
import br.ufg.inf.integrador.tradutores.TradutorVendasParaCanonico;
import org.apache.camel.Exchange;
import org.apache.camel.LoggingLevel;
import org.apache.camel.Processor;
import org.apache.camel.builder.RouteBuilder;
import org.apache.camel.spi.IdempotentRepository;
import org.apache.camel.support.processor.idempotent.MemoryIdempotentRepository;

import java.util.Map;

import static br.ufg.inf.integrador.rotas.Cabecalhos.*;
import static br.ufg.inf.integrador.rotas.Endpoints.*;

/**
 * Rotas do integrador (Camel Java DSL). Visão geral do fluxo:
 *
 * <pre>
 *  Redis Pub/Sub --&gt; seda:eventos-recebidos --&gt; recepcao --&gt; receptor-idempotente --&gt; roteador-por-conteudo
 *  (crud-eventos)     (canal interno)          (desserializa    (descarta eventos         (origem VENDAS ou CRM?)
 *                                               + Message Filter) já processados)           |              |
 *                                                                                vendas-para-crm   crm-para-vendas
 *                                                                                (DELETE ? exclusão : upsert)
 *
 *  upsert: tradutor origem-&gt;canônico -&gt; resolvedor canônico -&gt; [sem alteração? encerra]
 *          -&gt; tradutor canônico-&gt;destino -&gt; adaptador do destino -&gt; registrador (MDC + mapeamento)
 *
 *  Falhas técnicas: 3 reentregas com back-off -&gt; dead-letter-channel
 *  Mensagens inválidas: direto -&gt; dead-letter-channel
 * </pre>
 */
public class RotasIntegracao extends RouteBuilder {

    /** Entidade de cada sistema que corresponde ao cliente canônico. */
    public static final Map<Sistema, String> ENTIDADES_COMPARTILHADAS =
            Map.of(Sistema.VENDAS, "Cliente", Sistema.CRM, "Contato");

    private final ArmazemCanonico armazem;
    private final Map<Sistema, AdaptadorDestino> adaptadores;
    private final DestinoDeadLetter deadLetter;
    private final IdempotentRepository eventosProcessados =
            MemoryIdempotentRepository.memoryIdempotentRepository(10_000);
    private long atrasoReentregaMs = 250;

    public RotasIntegracao(ArmazemCanonico armazem, AdaptadorDestino vendas, AdaptadorDestino crm,
                           DestinoDeadLetter deadLetter) {
        this.armazem = armazem;
        this.adaptadores = Map.of(Sistema.VENDAS, vendas, Sistema.CRM, crm);
        this.deadLetter = deadLetter;
    }

    /** Permite acelerar os testes de reentrega. */
    public RotasIntegracao comAtrasoReentrega(long ms) {
        this.atrasoReentregaMs = ms;
        return this;
    }

    @Override
    public void configure() {
        // ---- Tratamento de erros -------------------------------------------------------
        // Dead Letter Channel: falha técnica (ex.: MongoDB fora do ar) é reentregue 3 vezes
        // com back-off exponencial; persistindo, a mensagem ORIGINAL vai para a DLQ.
        errorHandler(deadLetterChannel(DEAD_LETTER)
                .useOriginalMessage()
                .maximumRedeliveries(3)
                .redeliveryDelay(atrasoReentregaMs)
                .useExponentialBackOff()
                .backOffMultiplier(2)
                .retryAttemptedLogLevel(LoggingLevel.WARN));

        // Invalid Message Channel: mensagem malformada não melhora com reentrega.
        onException(DadosInvalidosException.class)
                .handled(true)
                .maximumRedeliveries(0)
                .useOriginalMessage()
                .log(LoggingLevel.WARN, "[INVALIDA] ${exception.message}")
                .to(DEAD_LETTER);

        // ---- Entrada --------------------------------------------------------------------
        // Event-Driven Consumer: o assinante Redis deposita cada mensagem nesta fila;
        // um único consumidor preserva a ordem dos eventos.
        from(ENTRADA_REDIS).routeId("entrada-redis")
                .to(RECEPCAO);

        from(RECEPCAO).routeId("recepcao")
                .process(new DesserializadorEvento())
                .log("[RECEBIDO] ${header.operacao} ${header.entidade}#${header.idOrigem} de ${header.origem} (evento ${header.idEvento})")
                // Message Filter: só entidades que fazem parte do modelo canônico seguem
                .choice()
                    .when(this::entidadeCompartilhada).to(DEDUPLICACAO)
                    .otherwise().log("[FILTRADO] ${header.entidade} não pertence ao modelo canônico; evento descartado")
                .end();

        // Idempotent Receiver: o mesmo evento (mesmo idEvento) não é aplicado duas vezes
        from(DEDUPLICACAO).routeId("receptor-idempotente")
                .idempotentConsumer(header(ID_EVENTO), eventosProcessados).skipDuplicate(false)
                .choice()
                    .when(exchangeProperty(Exchange.DUPLICATE_MESSAGE).isEqualTo(true))
                        .log(LoggingLevel.WARN, "[DUPLICADO] evento ${header.idEvento} já foi processado; ignorado")
                    .otherwise()
                        .to(ROTEADOR)
                .end();

        // Content-Based Router: escolhe o fluxo de acordo com o sistema de origem
        from(ROTEADOR).routeId("roteador-por-conteudo")
                .choice()
                    .when(header(ORIGEM).isEqualTo(Sistema.VENDAS.name())).to(fluxo(Sistema.VENDAS))
                    .when(header(ORIGEM).isEqualTo(Sistema.CRM.name())).to(fluxo(Sistema.CRM))
                .end();

        // ---- Fluxos de sincronização (um por sentido) ------------------------------------
        configurarFluxo(Sistema.VENDAS, new TradutorVendasParaCanonico(), new TradutorCanonicoParaCrm());
        configurarFluxo(Sistema.CRM, new TradutorCrmParaCanonico(), new TradutorCanonicoParaVendas());

        // ---- Dead Letter Channel ---------------------------------------------------------
        from(DEAD_LETTER).routeId("dead-letter-channel")
                .log(LoggingLevel.ERROR, "[DLQ] mensagem desviada para o Dead Letter Channel: ${exception.message}")
                .process(new ProcessadorDeadLetter(deadLetter));
    }

    private void configurarFluxo(Sistema origem, Processor origemParaCanonico, Processor canonicoParaDestino) {
        Sistema destino = origem.outro();
        String nome = nomeFluxo(origem);

        from(fluxo(origem)).routeId(nome)
                .choice()
                    .when(header(OPERACAO).isEqualTo(Operacao.DELETE.name())).to(exclusao(origem))
                    .otherwise().to(upsert(origem))
                .end();

        from(upsert(origem)).routeId(nome + "-upsert")
                .process(origemParaCanonico)                    // Message Translator: origem -> MDC
                .process(new ResolvedorCanonico(armazem))       // idCanonico + mapeamento de ids
                .choice()
                    .when(header(SEM_ALTERACAO).isEqualTo(true))
                        .log("[SEM ALTERACAO] dados compartilhados de ${header.origem}#${header.idOrigem} não mudaram; nada a enviar")
                    .otherwise()
                        .process(canonicoParaDestino)           // Message Translator: MDC -> destino
                        .process(adaptadores.get(destino))      // Channel Adapter: grava no destino
                        .process(new RegistradorSincronizacao(armazem))
                        .log("[SINCRONIZADO] ${header.operacao} ${header.origem}#${header.idOrigem} -> ${header.destino}#${header.idDestino} (canônico ${header.idCanonico})")
                .end();

        from(exclusao(origem)).routeId(nome + "-exclusao")
                .process(new ProcessadorExclusao(armazem, adaptadores))
                .log("[SINCRONIZADO] DELETE ${header.origem}#${header.idOrigem} -> ${header.destino}#${header.idDestino}");
    }

    private boolean entidadeCompartilhada(Exchange exchange) {
        Sistema origem = Sistema.valueOf(exchange.getIn().getHeader(ORIGEM, String.class));
        return ENTIDADES_COMPARTILHADAS.get(origem).equals(exchange.getIn().getHeader(ENTIDADE, String.class));
    }
}
