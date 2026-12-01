package br.ufg.inf.integrador.redis;

import br.ufg.inf.integrador.rotas.Endpoints;
import io.lettuce.core.RedisClient;
import io.lettuce.core.pubsub.RedisPubSubAdapter;
import io.lettuce.core.pubsub.StatefulRedisPubSubConnection;
import org.apache.camel.ProducerTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Event-Driven Consumer: assina o canal Pub/Sub do Redis (cliente Lettuce) e entrega
 * cada mensagem ao Camel via {@link ProducerTemplate}.
 *
 * <p>O componente camel-spring-redis não funcionou bem no tutorial de referência,
 * por isso a assinatura é feita com Lettuce, como lá. A entrega vai para uma fila
 * SEDA, liberando imediatamente a thread de I/O do Lettuce.</p>
 */
public class AssinanteRedis implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(AssinanteRedis.class);

    private final RedisClient cliente;
    private final String canal;
    private final ProducerTemplate producer;
    private StatefulRedisPubSubConnection<String, String> conexao;

    public AssinanteRedis(String redisUrl, String canal, ProducerTemplate producer) {
        this.cliente = RedisClient.create(redisUrl);
        this.canal = canal;
        this.producer = producer;
    }

    public void iniciar() {
        conexao = cliente.connectPubSub();
        conexao.addListener(new RedisPubSubAdapter<>() {
            @Override
            public void message(String canalRecebido, String mensagem) {
                producer.sendBody(Endpoints.ENTRADA_REDIS, mensagem);
            }
        });
        conexao.sync().subscribe(canal);
        log.info("Assinando o canal Redis '{}'", canal);
    }

    @Override
    public void close() {
        if (conexao != null) {
            conexao.close();
        }
        cliente.shutdown();
    }
}
