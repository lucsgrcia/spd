package br.ufg.inf.integrador.tradutores;

import br.ufg.inf.crm.modelo.Contato;
import br.ufg.inf.crm.modelo.Nome;
import br.ufg.inf.crm.modelo.StatusContato;
import br.ufg.inf.integrador.canonico.ClienteCanonico;
import org.apache.camel.Exchange;
import org.apache.camel.Processor;

import java.time.LocalDate;

/** Message Translator: ClienteCanonico -&gt; Contato do Sistema de CRM (ODM). */
public class TradutorCanonicoParaCrm implements Processor {

    public static Contato traduzir(ClienteCanonico c) {
        Contato contato = new Contato(
                new Nome(c.getPrenome(), c.getSobrenome()),
                c.getCpf(),
                c.getDataNascimento() == null ? null : LocalDate.parse(c.getDataNascimento()),
                c.getEmail(),
                c.getTelefone());
        contato.setStatus(c.isAtivo() ? StatusContato.ATIVO : StatusContato.INATIVO);
        return contato;
    }

    @Override
    public void process(Exchange exchange) {
        exchange.getIn().setBody(traduzir(exchange.getIn().getBody(ClienteCanonico.class)));
    }
}
