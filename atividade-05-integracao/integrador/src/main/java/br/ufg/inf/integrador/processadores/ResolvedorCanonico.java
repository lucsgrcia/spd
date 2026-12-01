package br.ufg.inf.integrador.processadores;

import br.ufg.inf.comum.Sistema;
import br.ufg.inf.integrador.canonico.ArmazemCanonico;
import br.ufg.inf.integrador.canonico.ClienteCanonico;
import br.ufg.inf.integrador.canonico.MapeamentoId;
import org.apache.camel.Exchange;
import org.apache.camel.Processor;

import java.util.UUID;

import static br.ufg.inf.integrador.rotas.Cabecalhos.*;

/**
 * Associa o cliente canônico recém-traduzido a um {@code idCanonico}, usando o
 * mapeamento de identificadores (id local da origem -&gt; idCanonico -&gt; id no destino).
 * Se a origem ainda não tem mapeamento, gera um novo UUID.
 *
 * <p>Também detecta quando nada mudou nos dados compartilhados (ex.: no CRM só foi
 * registrada uma interação) para evitar escritas inúteis no destino.</p>
 *
 * <p>Nada é gravado aqui: o registro só é confirmado pelo {@link RegistradorSincronizacao}
 * depois que o destino aceitar a escrita.</p>
 */
public class ResolvedorCanonico implements Processor {

    private final ArmazemCanonico armazem;

    public ResolvedorCanonico(ArmazemCanonico armazem) {
        this.armazem = armazem;
    }

    @Override
    public void process(Exchange exchange) {
        Sistema origem = Sistema.valueOf(exchange.getIn().getHeader(ORIGEM, String.class));
        String idOrigem = exchange.getIn().getHeader(ID_ORIGEM, String.class);
        ClienteCanonico recebido = exchange.getIn().getBody(ClienteCanonico.class);

        MapeamentoId mapeamento = armazem.mapeamentoPorIdLocal(origem, idOrigem)
                .orElseGet(() -> new MapeamentoId(UUID.randomUUID().toString()));
        mapeamento.definirId(origem, idOrigem);
        recebido.setIdCanonico(mapeamento.getIdCanonico());

        ClienteCanonico atual = armazem.canonico(mapeamento.getIdCanonico()).orElse(null);
        String idDestino = mapeamento.idEm(origem.outro());
        boolean semAlteracao = idDestino != null && recebido.mesmosDados(atual);

        exchange.getIn().setHeader(ID_CANONICO, mapeamento.getIdCanonico());
        exchange.getIn().setHeader(ID_DESTINO, idDestino);
        exchange.getIn().setHeader(SEM_ALTERACAO, semAlteracao);
        exchange.setProperty(PROP_CANONICO, recebido);
        exchange.setProperty(PROP_MAPEAMENTO, mapeamento);
    }
}
