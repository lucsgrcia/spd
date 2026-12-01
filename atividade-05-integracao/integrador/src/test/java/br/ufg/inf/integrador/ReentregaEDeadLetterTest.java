package br.ufg.inf.integrador;

import br.ufg.inf.comum.EventoCrud;
import br.ufg.inf.comum.Json;
import br.ufg.inf.comum.Operacao;
import br.ufg.inf.comum.Sistema;
import br.ufg.inf.integrador.adaptadores.AdaptadorDestino;
import br.ufg.inf.integrador.canonico.ArmazemCanonico;
import br.ufg.inf.integrador.dlq.DeadLetterEmMemoria;
import br.ufg.inf.vendas.modelo.Cliente;
import org.apache.camel.Exchange;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;

import static br.ufg.inf.integrador.rotas.Cabecalhos.ID_DESTINO;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Tolerância a falhas: o destino é substituído por um adaptador que falha de propósito
 * (simulando o MongoDB fora do ar) para exercitar as reentregas e o Dead Letter Channel.
 */
class ReentregaEDeadLetterTest {

    @TempDir
    Path tmp;

    private final DeadLetterEmMemoria deadLetter = new DeadLetterEmMemoria();
    private Integrador integrador;

    /** Destino que falha nas primeiras N tentativas. */
    static class DestinoInstavel implements AdaptadorDestino {
        final AtomicInteger tentativas = new AtomicInteger();
        private final int falhas;

        DestinoInstavel(int falhas) {
            this.falhas = falhas;
        }

        @Override
        public Sistema sistema() {
            return Sistema.CRM;
        }

        @Override
        public void process(Exchange exchange) {
            if (tentativas.incrementAndGet() <= falhas) {
                throw new IllegalStateException("MongoDB indisponível (falha simulada)");
            }
            exchange.getIn().setHeader(ID_DESTINO, "contato-simulado");
        }

        @Override
        public void excluir(String idLocal) {
        }
    }

    private ArmazemCanonico iniciarCom(DestinoInstavel crm) throws Exception {
        ArmazemCanonico armazem = new ArmazemCanonico(tmp.resolve("integrador.db").toString());
        integrador = new Integrador(new ConfiguracaoIntegrador(null, null, null, null, null, null), deadLetter)
                .iniciarCom(armazem, new DestinoInstavel(Integer.MAX_VALUE), crm, 10);
        return armazem;
    }

    private static String eventoClienteCriado() {
        Cliente cliente = new Cliente("Maria Clara Souza", "529.982.247-25", "15/03/1990",
                "maria@exemplo.com", "(62) 99876-5432");
        cliente.setId(7);
        return EventoCrud.novo(Sistema.VENDAS, "Cliente", Operacao.CREATE, "7",
                Json.mapper().valueToTree(cliente)).paraJson();
    }

    @AfterEach
    void encerrar() {
        integrador.close();
    }

    @Test
    void falhaTemporariaEhSuperadaPelasReentregas() throws Exception {
        DestinoInstavel crm = new DestinoInstavel(2);
        ArmazemCanonico armazem = iniciarCom(crm);

        integrador.enviar(eventoClienteCriado());

        assertEquals(3, crm.tentativas.get(), "1 tentativa + 2 reentregas");
        assertTrue(deadLetter.registros().isEmpty());
        assertEquals("contato-simulado",
                armazem.mapeamentoPorIdLocal(Sistema.VENDAS, "7").orElseThrow().getIdCrm());
    }

    @Test
    void falhaPersistenteVaiParaODeadLetterChannel() throws Exception {
        DestinoInstavel crm = new DestinoInstavel(Integer.MAX_VALUE);
        ArmazemCanonico armazem = iniciarCom(crm);
        String evento = eventoClienteCriado();

        integrador.enviar(evento);

        assertEquals(4, crm.tentativas.get(), "1 tentativa + 3 reentregas");
        assertEquals(1, deadLetter.registros().size());
        var registro = Json.mapper().readTree(deadLetter.registros().get(0));
        assertTrue(registro.get("erro").asText().contains("MongoDB indisponível"));
        assertEquals(evento, registro.get("mensagemOriginal").asText(), "a DLQ guarda a mensagem original");
        assertTrue(armazem.mapeamentoPorIdLocal(Sistema.VENDAS, "7").isEmpty(),
                "nada é confirmado no modelo canônico se o destino não gravou");
    }
}
