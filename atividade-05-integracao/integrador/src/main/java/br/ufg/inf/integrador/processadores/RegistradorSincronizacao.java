package br.ufg.inf.integrador.processadores;

import br.ufg.inf.comum.Sistema;
import br.ufg.inf.integrador.canonico.ArmazemCanonico;
import br.ufg.inf.integrador.canonico.ClienteCanonico;
import br.ufg.inf.integrador.canonico.MapeamentoId;
import org.apache.camel.Exchange;
import org.apache.camel.Processor;

import java.time.Instant;

import static br.ufg.inf.integrador.rotas.Cabecalhos.*;

/**
 * Último passo do fluxo: depois que o destino aceitou a escrita, grava a versão
 * canônica e o mapeamento de ids (com o id que o destino gerou) na mesma transação.
 */
public class RegistradorSincronizacao implements Processor {

    private final ArmazemCanonico armazem;

    public RegistradorSincronizacao(ArmazemCanonico armazem) {
        this.armazem = armazem;
    }

    @Override
    public void process(Exchange exchange) {
        Sistema origem = Sistema.valueOf(exchange.getIn().getHeader(ORIGEM, String.class));
        String agora = Instant.now().toString();

        ClienteCanonico canonico = exchange.getProperty(PROP_CANONICO, ClienteCanonico.class);
        canonico.setAtualizadoEm(agora);

        MapeamentoId mapeamento = exchange.getProperty(PROP_MAPEAMENTO, MapeamentoId.class);
        mapeamento.definirId(origem.outro(), exchange.getIn().getHeader(ID_DESTINO, String.class));
        mapeamento.setUltimaAtualizacao(agora);
        mapeamento.setOrigemUltimaAtualizacao(origem.name());

        armazem.salvar(canonico, mapeamento);
    }
}
