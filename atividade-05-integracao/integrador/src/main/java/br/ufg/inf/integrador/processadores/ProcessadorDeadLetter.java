package br.ufg.inf.integrador.processadores;

import br.ufg.inf.comum.Json;
import br.ufg.inf.integrador.dlq.DestinoDeadLetter;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.apache.camel.Exchange;
import org.apache.camel.Processor;

import java.time.Instant;

/**
 * Monta o registro da mensagem que falhou (mensagem original + motivo + rota)
 * e o entrega ao armazenamento do Dead Letter Channel, para análise e reprocessamento.
 */
public class ProcessadorDeadLetter implements Processor {

    private final DestinoDeadLetter destino;

    public ProcessadorDeadLetter(DestinoDeadLetter destino) {
        this.destino = destino;
    }

    @Override
    public void process(Exchange exchange) {
        Exception erro = exchange.getProperty(Exchange.EXCEPTION_CAUGHT, Exception.class);
        ObjectNode registro = Json.mapper().createObjectNode();
        registro.put("registradoEm", Instant.now().toString());
        registro.put("erro", erro == null ? "desconhecido" : erro.getClass().getSimpleName() + ": " + erro.getMessage());
        registro.put("rota", exchange.getProperty(Exchange.FAILURE_ROUTE_ID, String.class));
        registro.put("mensagemOriginal", exchange.getIn().getBody(String.class));
        destino.registrar(registro.toString());
    }
}
