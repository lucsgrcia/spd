package br.ufg.inf.integrador.tradutores;

import br.ufg.inf.comum.EventoCrud;
import br.ufg.inf.integrador.canonico.ClienteCanonico;
import br.ufg.inf.integrador.processadores.DadosInvalidosException;
import com.fasterxml.jackson.databind.JsonNode;
import org.apache.camel.Exchange;
import org.apache.camel.Processor;

import static br.ufg.inf.integrador.tradutores.Normalizacao.*;

/**
 * Message Translator: Contato do Sistema de CRM (ODM) -&gt; ClienteCanonico.
 *
 * <pre>
 * nome.primeiro / nome.sobrenome  -&gt; prenome / sobrenome
 * documento "52998224725"         -&gt; cpf "52998224725" (validado)
 * nascimento "1990-03-15"         -&gt; dataNascimento "1990-03-15" (validado)
 * emails[0] / telefones[0]        -&gt; email / telefone (só o principal é compartilhado)
 * status "INATIVO"                -&gt; ativo false
 * interacoes[]                    -&gt; (descartado: exclusivo do CRM)
 * </pre>
 */
public class TradutorCrmParaCanonico implements Processor {

    public static ClienteCanonico traduzir(JsonNode contato) {
        ClienteCanonico c = new ClienteCanonico();
        JsonNode nome = contato.path("nome");
        String prenome = texto(nome, "primeiro");
        if (prenome == null || prenome.isBlank()) {
            throw new DadosInvalidosException("nome é obrigatório");
        }
        c.setPrenome(prenome.trim());
        String sobrenome = texto(nome, "sobrenome");
        c.setSobrenome(sobrenome == null ? "" : sobrenome.trim());
        c.setCpf(cpfCanonico(texto(contato, "documento")));
        c.setDataNascimento(validarIso(texto(contato, "nascimento")));
        c.setEmail(email(primeiroDoArray(contato, "emails")));
        c.setTelefone(telefoneParaE164(primeiroDoArray(contato, "telefones")));
        c.setAtivo(!"INATIVO".equalsIgnoreCase(texto(contato, "status")));
        return c;
    }

    @Override
    public void process(Exchange exchange) {
        EventoCrud evento = exchange.getIn().getBody(EventoCrud.class);
        exchange.getIn().setBody(traduzir(evento.getDados()));
    }
}
