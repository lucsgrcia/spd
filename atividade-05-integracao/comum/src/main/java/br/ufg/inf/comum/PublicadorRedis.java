package br.ufg.inf.comum;

import io.lettuce.core.RedisClient;
import io.lettuce.core.api.StatefulRedisConnection;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Publicador de eventos no canal Pub/Sub do Redis (cliente Lettuce).
 *
 * <p>Falhas de publicação são registradas em log mas não desfazem a operação local:
 * a persistência do sistema de origem é a fonte da verdade. A perda de eventos
 * quando o Redis está fora do ar é uma limitação documentada no README
 * (a evolução natural seria o padrão Transactional Outbox).</p>
 */
public class PublicadorRedis implements PublicadorEventos, AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(PublicadorRedis.class);

    private final RedisClient cliente;
    private final String canal;
    private StatefulRedisConnection<String, String> conexao;

    public PublicadorRedis(String redisUrl, String canal) {
        this.cliente = RedisClient.create(redisUrl);
        this.canal = canal;
    }

    public PublicadorRedis(String redisUrl) {
        this(redisUrl, CanaisRedis.EVENTOS);
    }

    @Override
    public synchronized void publicar(EventoCrud evento) {
        try {
            if (conexao == null || !conexao.isOpen()) {
                conexao = cliente.connect();
            }
            long assinantes = conexao.sync().publish(canal, evento.paraJson());
            if (assinantes == 0) {
                log.warn("Evento {} publicado em '{}', mas nenhum assinante estava ouvindo (o integrador está parado?)",
                        evento, canal);
            } else {
                log.info("Evento publicado em '{}' ({} assinante(s)): {}", canal, assinantes, evento);
            }
        } catch (RuntimeException e) {
            log.error("Não foi possível publicar o evento {} no Redis: {}", evento, e.getMessage());
        }
    }

    @Override
    public synchronized void close() {
        if (conexao != null) {
            conexao.close();
        }
        cliente.shutdown();
    }
}
