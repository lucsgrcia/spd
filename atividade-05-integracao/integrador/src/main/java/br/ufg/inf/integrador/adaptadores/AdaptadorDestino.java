package br.ufg.inf.integrador.adaptadores;

import br.ufg.inf.comum.Sistema;
import org.apache.camel.Processor;

/**
 * Channel Adapter (EIP): ponto onde a mensagem sai do integrador e vira uma
 * operação na camada de persistência do sistema destino.
 *
 * <p>Como {@link Processor}: grava o corpo (objeto no modelo do destino), criando
 * ou atualizando conforme o cabeçalho {@code idDestino}, e devolve nesse mesmo
 * cabeçalho o id local resultante.</p>
 */
public interface AdaptadorDestino extends Processor {

    Sistema sistema();

    void excluir(String idLocal);
}
