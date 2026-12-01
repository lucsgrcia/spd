package br.ufg.inf.integrador.processadores;

import br.ufg.inf.comum.Sistema;
import br.ufg.inf.integrador.adaptadores.AdaptadorDestino;
import br.ufg.inf.integrador.canonico.ArmazemCanonico;
import br.ufg.inf.integrador.canonico.MapeamentoId;
import org.apache.camel.Exchange;
import org.apache.camel.Processor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.Optional;

import static br.ufg.inf.integrador.rotas.Cabecalhos.*;

/**
 * Propaga um DELETE: localiza o registro correspondente no destino pelo mapeamento
 * de ids, exclui-o e remove o canônico. Sem mapeamento não há o que propagar.
 */
public class ProcessadorExclusao implements Processor {

    private static final Logger log = LoggerFactory.getLogger(ProcessadorExclusao.class);

    private final ArmazemCanonico armazem;
    private final Map<Sistema, AdaptadorDestino> adaptadores;

    public ProcessadorExclusao(ArmazemCanonico armazem, Map<Sistema, AdaptadorDestino> adaptadores) {
        this.armazem = armazem;
        this.adaptadores = adaptadores;
    }

    @Override
    public void process(Exchange exchange) {
        Sistema origem = Sistema.valueOf(exchange.getIn().getHeader(ORIGEM, String.class));
        Sistema destino = origem.outro();
        String idOrigem = exchange.getIn().getHeader(ID_ORIGEM, String.class);

        Optional<MapeamentoId> mapeamento = armazem.mapeamentoPorIdLocal(origem, idOrigem);
        if (mapeamento.isEmpty()) {
            log.info("{}#{} não tem correspondente no {}: nada a excluir", origem, idOrigem, destino);
            return;
        }
        String idDestino = mapeamento.get().idEm(destino);
        if (idDestino != null) {
            adaptadores.get(destino).excluir(idDestino);
        }
        armazem.excluir(mapeamento.get().getIdCanonico());
        exchange.getIn().setHeader(ID_CANONICO, mapeamento.get().getIdCanonico());
        exchange.getIn().setHeader(ID_DESTINO, idDestino);
    }
}
