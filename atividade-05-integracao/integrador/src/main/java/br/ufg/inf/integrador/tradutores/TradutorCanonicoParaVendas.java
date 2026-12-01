package br.ufg.inf.integrador.tradutores;

import br.ufg.inf.integrador.canonico.ClienteCanonico;
import br.ufg.inf.vendas.modelo.Cliente;
import org.apache.camel.Exchange;
import org.apache.camel.Processor;

import static br.ufg.inf.integrador.tradutores.Normalizacao.*;

/** Message Translator: ClienteCanonico -&gt; Cliente do Sistema de Vendas (ORM). */
public class TradutorCanonicoParaVendas implements Processor {

    public static Cliente traduzir(ClienteCanonico c) {
        Cliente cliente = new Cliente(
                juntarNome(c.getPrenome(), c.getSobrenome()),
                cpfComMascara(c.getCpf()),
                dataIsoParaBr(c.getDataNascimento()),
                c.getEmail(),
                telefoneE164ParaNacional(c.getTelefone()));
        cliente.setAtivo(c.isAtivo());
        return cliente;
    }

    @Override
    public void process(Exchange exchange) {
        exchange.getIn().setBody(traduzir(exchange.getIn().getBody(ClienteCanonico.class)));
    }
}
