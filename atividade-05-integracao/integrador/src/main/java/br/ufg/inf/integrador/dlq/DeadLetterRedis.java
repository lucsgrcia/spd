package br.ufg.inf.integrador.dlq;

import io.lettuce.core.RedisClient;
import io.lettuce.core.api.StatefulRedisConnection;

import java.util.List;

/** Dead Letter Channel persistido em uma lista Redis (LPUSH). */
public class DeadLetterRedis implements DestinoDeadLetter, AutoCloseable {

    private final RedisClient cliente;
    private final String chave;
    private StatefulRedisConnection<String, String> conexao;

    public DeadLetterRedis(String redisUrl, String chave) {
        this.cliente = RedisClient.create(redisUrl);
        this.chave = chave;
    }

    private synchronized StatefulRedisConnection<String, String> conexao() {
        if (conexao == null || !conexao.isOpen()) {
            conexao = cliente.connect();
        }
        return conexao;
    }

    @Override
    public void registrar(String registroJson) {
        conexao().sync().lpush(chave, registroJson);
    }

    public List<String> listar() {
        return conexao().sync().lrange(chave, 0, -1);
    }

    @Override
    public synchronized void close() {
        if (conexao != null) {
            conexao.close();
        }
        cliente.shutdown();
    }
}
