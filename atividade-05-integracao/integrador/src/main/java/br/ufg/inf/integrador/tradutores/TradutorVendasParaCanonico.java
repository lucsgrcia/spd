package br.ufg.inf.integrador.tradutores;

import br.ufg.inf.comum.EventoCrud;
import br.ufg.inf.integrador.canonico.ClienteCanonico;
import com.fasterxml.jackson.databind.JsonNode;
import org.apache.camel.Exchange;
import org.apache.camel.Processor;

import static br.ufg.inf.integrador.tradutores.Normalizacao.*;

/**
 * Message Translator: Cliente do Sistema de Vendas (ORM) -&gt; ClienteCanonico.
 *
 * <pre>
 * nomeCompleto "Maria Clara Souza" -&gt; prenome "Maria", sobrenome "Clara Souza"
 * cpf "529.982.247-25"             -&gt; cpf "52998224725"
 * dataNascimento "15/03/1990"      -&gt; dataNascimento "1990-03-15"
 * telefone "(62) 99876-5432"       -&gt; telefone "+5562998765432"
 * ativo true                       -&gt; ativo true
 * </pre>
 */
public class TradutorVendasParaCanonico implements Processor {

    public static ClienteCanonico traduzir(JsonNode cliente) {
        ClienteCanonico c = new ClienteCanonico();
        String[] nome = separarNome(texto(cliente, "nomeCompleto"));
        c.setPrenome(nome[0]);
        c.setSobrenome(nome[1]);
        c.setCpf(cpfCanonico(texto(cliente, "cpf")));
        c.setDataNascimento(dataBrParaIso(texto(cliente, "dataNascimento")));
        c.setEmail(email(texto(cliente, "email")));
        c.setTelefone(telefoneParaE164(texto(cliente, "telefone")));
        c.setAtivo(cliente.path("ativo").asBoolean(true));
        return c;
    }

    @Override
    public void process(Exchange exchange) {
        EventoCrud evento = exchange.getIn().getBody(EventoCrud.class);
        exchange.getIn().setBody(traduzir(evento.getDados()));
    }
}
