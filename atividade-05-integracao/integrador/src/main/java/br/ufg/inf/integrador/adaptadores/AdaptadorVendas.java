package br.ufg.inf.integrador.adaptadores;

import br.ufg.inf.comum.Sistema;
import br.ufg.inf.vendas.SistemaVendas;
import br.ufg.inf.vendas.modelo.Cliente;
import org.apache.camel.Exchange;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static br.ufg.inf.integrador.rotas.Cabecalhos.ID_DESTINO;

/**
 * Grava no Sistema de Vendas (SQLite) pela própria camada ORM do Módulo 1. Os
 * repositórios são criados SEM publicador: a escrita do integrador não gera eco.
 */
public class AdaptadorVendas implements AdaptadorDestino {

    private static final Logger log = LoggerFactory.getLogger(AdaptadorVendas.class);

    private final SistemaVendas vendas;

    public AdaptadorVendas(SistemaVendas vendas) {
        this.vendas = vendas;
    }

    @Override
    public Sistema sistema() {
        return Sistema.VENDAS;
    }

    @Override
    public void process(Exchange exchange) {
        Cliente recebido = exchange.getIn().getBody(Cliente.class);
        String idDestino = exchange.getIn().getHeader(ID_DESTINO, String.class);

        Cliente alvo = idDestino == null ? null
                : vendas.clientes().buscarPorId(Integer.valueOf(idDestino)).orElse(null);
        if (alvo == null) {
            // correspondência pela chave natural: evita duplicar um cliente já cadastrado
            alvo = vendas.clientes().buscarPorCampo("cpf", recebido.getCpf()).stream().findFirst().orElse(null);
            if (alvo != null) {
                log.info("[VENDAS] cliente {} já existia com o CPF {}; será vinculado em vez de duplicado",
                        alvo.getId(), recebido.getCpf());
            }
        }

        if (alvo == null) {
            alvo = vendas.clientes().criar(recebido);
            log.info("[VENDAS] cliente criado: {}", alvo);
        } else {
            alvo.copiarDadosCadastrais(recebido); // preserva id e pedidos
            vendas.clientes().atualizar(alvo);
            log.info("[VENDAS] cliente atualizado: {}", alvo);
        }
        exchange.getIn().setHeader(ID_DESTINO, String.valueOf(alvo.getId()));
        exchange.getIn().setBody(alvo);
    }

    @Override
    public void excluir(String idLocal) {
        vendas.clientes().buscarPorId(Integer.valueOf(idLocal)).ifPresentOrElse(c -> {
            vendas.excluirCliente(c);
            log.info("[VENDAS] cliente excluído: {}", c);
        }, () -> log.info("[VENDAS] cliente {} já não existia", idLocal));
    }
}
