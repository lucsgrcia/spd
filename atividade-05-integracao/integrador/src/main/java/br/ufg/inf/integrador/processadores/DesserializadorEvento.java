package br.ufg.inf.integrador.processadores;

import br.ufg.inf.comum.EventoCrud;
import br.ufg.inf.comum.Json;
import com.fasterxml.jackson.core.JsonProcessingException;
import org.apache.camel.Exchange;
import org.apache.camel.Message;
import org.apache.camel.Processor;

import static br.ufg.inf.integrador.rotas.Cabecalhos.*;

/**
 * Converte o JSON recebido do canal em {@link EventoCrud} e promove os metadados
 * do envelope a cabeçalhos, para que roteadores e filtros não precisem abrir o corpo.
 */
public class DesserializadorEvento implements Processor {

    @Override
    public void process(Exchange exchange) {
        String json = exchange.getIn().getBody(String.class);
        EventoCrud evento;
        try {
            evento = Json.ler(json, EventoCrud.class);
        } catch (JsonProcessingException e) {
            throw new DadosInvalidosException("mensagem não é um EventoCrud válido: " + e.getOriginalMessage());
        }
        if (evento == null || evento.getIdEvento() == null || evento.getOrigem() == null
                || evento.getEntidade() == null || evento.getOperacao() == null || evento.getIdOrigem() == null) {
            throw new DadosInvalidosException(
                    "envelope incompleto: idEvento, origem, entidade, operacao e idOrigem são obrigatórios");
        }
        Message in = exchange.getIn();
        in.setHeader(ID_EVENTO, evento.getIdEvento());
        in.setHeader(ORIGEM, evento.getOrigem().name());
        in.setHeader(DESTINO, evento.getOrigem().outro().name());
        in.setHeader(ENTIDADE, evento.getEntidade());
        in.setHeader(OPERACAO, evento.getOperacao().name());
        in.setHeader(ID_ORIGEM, evento.getIdOrigem());
        in.setBody(evento);
    }
}
