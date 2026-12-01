package br.ufg.inf.integrador;

import br.ufg.inf.comum.CanaisRedis;
import br.ufg.inf.comum.PublicadorRedis;
import br.ufg.inf.crm.SistemaCrm;
import br.ufg.inf.crm.modelo.Contato;
import br.ufg.inf.integrador.dlq.DeadLetterRedis;
import br.ufg.inf.vendas.SistemaVendas;
import br.ufg.inf.vendas.modelo.Cliente;
import io.lettuce.core.RedisClient;
import io.lettuce.core.api.StatefulRedisConnection;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import redis.embedded.RedisServer;

import java.net.ServerSocket;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Teste ponta a ponta com o canal Pub/Sub real: Redis embarcado + MongoDB embarcado +
 * SQLite. As aplicações publicam pelo {@link PublicadorRedis}; o integrador assina o
 * canal com Lettuce. Como a entrega é assíncrona, o teste aguarda (Awaitility).
 */
class FluxoRedisPontaAPontaTest {

    private static RedisServer redis;
    private static String redisUrl;

    @TempDir
    Path tmp;

    @BeforeAll
    static void iniciarRedis() throws Exception {
        int porta;
        try (ServerSocket s = new ServerSocket(0)) {
            porta = s.getLocalPort();
        }
        redis = RedisServer.newRedisServer().port(porta).setting("bind 127.0.0.1").build();
        redis.start();
        redisUrl = "redis://127.0.0.1:" + porta;
    }

    @AfterAll
    static void pararRedis() throws Exception {
        redis.stop();
    }

    @Test
    void sincronizacaoBidirecionalPeloCanalRedis() throws Exception {
        String mongo = MongoEmbarcado.url();
        String banco = "crm_ponta_a_ponta";
        String arquivoVendas = tmp.resolve("vendas.db").toString();
        ConfiguracaoIntegrador config = new ConfiguracaoIntegrador(redisUrl, CanaisRedis.EVENTOS, mongo, banco,
                arquivoVendas, tmp.resolve("integrador.db").toString());

        try (DeadLetterRedis deadLetter = new DeadLetterRedis(redisUrl, CanaisRedis.DEAD_LETTER);
             Integrador integrador = new Integrador(config, deadLetter).iniciar(10);
             PublicadorRedis publicadorVendas = new PublicadorRedis(redisUrl);
             PublicadorRedis publicadorCrm = new PublicadorRedis(redisUrl);
             SistemaVendas vendas = new SistemaVendas(arquivoVendas, publicadorVendas);
             SistemaCrm crm = new SistemaCrm(mongo, banco, publicadorCrm)) {

            // 1. Vendas -> canal -> integrador -> CRM
            Cliente cliente = vendas.clientes().criar(new Cliente("Maria Clara Souza", "529.982.247-25",
                    "15/03/1990", "maria@exemplo.com", "(62) 99876-5432"));
            await().atMost(Duration.ofSeconds(15)).until(() -> crm.contatos().listarTodos().size() == 1);
            Contato contato = crm.contatos().listarTodos().get(0);
            assertEquals("52998224725", contato.getDocumento());

            // 2. CRM -> canal -> integrador -> Vendas
            contato.definirEmailPrincipal("maria.crm@exemplo.com");
            crm.contatos().atualizar(contato);
            await().atMost(Duration.ofSeconds(15)).until(() ->
                    "maria.crm@exemplo.com".equals(vendas.clientes().buscarPorId(cliente.getId()).orElseThrow().getEmail()));

            // 3. exclusão no CRM propaga para o Vendas
            crm.contatos().excluir(contato);
            await().atMost(Duration.ofSeconds(15)).until(() -> vendas.clientes().buscarPorId(cliente.getId()).isEmpty());

            // 4. mensagem malformada publicada no canal termina na lista Redis do Dead Letter Channel
            RedisClient cliente_redis = RedisClient.create(redisUrl);
            try (StatefulRedisConnection<String, String> conexao = cliente_redis.connect()) {
                conexao.sync().publish(CanaisRedis.EVENTOS, "{mensagem quebrada");
            } finally {
                cliente_redis.shutdown();
            }
            await().atMost(Duration.ofSeconds(15)).until(() -> deadLetter.listar().size() == 1);
            List<String> dlq = deadLetter.listar();
            assertTrue(dlq.get(0).contains("{mensagem quebrada"));
        }
    }
}
