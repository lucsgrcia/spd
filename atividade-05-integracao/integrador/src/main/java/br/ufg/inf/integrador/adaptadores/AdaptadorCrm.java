package br.ufg.inf.integrador.adaptadores;

import br.ufg.inf.comum.Sistema;
import br.ufg.inf.crm.modelo.Contato;
import br.ufg.inf.crm.persistencia.RepositorioContatos;
import org.apache.camel.Exchange;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static br.ufg.inf.integrador.rotas.Cabecalhos.ID_DESTINO;

/**
 * Grava no CRM (MongoDB) pela própria camada ODM do Módulo 2. O repositório é criado
 * SEM publicador: a escrita feita pelo integrador não gera novo evento (evita eco).
 */
public class AdaptadorCrm implements AdaptadorDestino {

    private static final Logger log = LoggerFactory.getLogger(AdaptadorCrm.class);

    private final RepositorioContatos contatos;

    public AdaptadorCrm(RepositorioContatos contatos) {
        this.contatos = contatos;
    }

    @Override
    public Sistema sistema() {
        return Sistema.CRM;
    }

    @Override
    public void process(Exchange exchange) {
        Contato recebido = exchange.getIn().getBody(Contato.class);
        String idDestino = exchange.getIn().getHeader(ID_DESTINO, String.class);

        Contato alvo = contatos.buscarPorId(idDestino).orElse(null);
        if (alvo == null) {
            // sem mapeamento: o cliente pode já existir no CRM (cadastrado antes da integração).
            // Correspondência pela chave natural evita criar um contato duplicado.
            alvo = contatos.buscarPorDocumento(recebido.getDocumento()).stream().findFirst().orElse(null);
            if (alvo != null) {
                log.info("[CRM] contato {} já existia com o CPF {}; será vinculado em vez de duplicado",
                        alvo.getId(), recebido.getDocumento());
            }
        }

        if (alvo == null) {
            alvo = contatos.criar(recebido);
            log.info("[CRM] contato criado: {}", alvo);
        } else {
            alvo.copiarDadosCadastrais(recebido); // preserva interações e contatos secundários
            contatos.atualizar(alvo);
            log.info("[CRM] contato atualizado: {}", alvo);
        }
        exchange.getIn().setHeader(ID_DESTINO, alvo.getId().toHexString());
        exchange.getIn().setBody(alvo);
    }

    @Override
    public void excluir(String idLocal) {
        contatos.buscarPorId(idLocal).ifPresentOrElse(c -> {
            contatos.excluir(c);
            log.info("[CRM] contato excluído: {}", c);
        }, () -> log.info("[CRM] contato {} já não existia", idLocal));
    }
}
