package br.ufg.inf.integrador;

import br.ufg.inf.comum.Configuracao;
import de.flapdoodle.embed.mongo.config.Net;
import de.flapdoodle.embed.mongo.distribution.Version;
import de.flapdoodle.embed.mongo.transitions.Mongod;
import de.flapdoodle.embed.mongo.transitions.RunningMongodProcess;
import de.flapdoodle.reverse.TransitionWalker;
import de.flapdoodle.reverse.transitions.Start;
import redis.embedded.RedisServer;

/**
 * Sobe Redis e MongoDB embarcados nas portas padrão (6379 e 27017) para quem não tem
 * Docker nem os serviços instalados. Os dados são temporários (somem ao encerrar).
 *
 * <pre>mvn -pl integrador exec:java@infra</pre>
 */
public class InfraLocal {

    public static void main(String[] args) throws Exception {
        int portaRedis = Integer.parseInt(Configuracao.obter("infra.redis.porta", "INFRA_REDIS_PORTA", "6379"));
        int portaMongo = Integer.parseInt(Configuracao.obter("infra.mongo.porta", "INFRA_MONGO_PORTA", "27017"));

        RedisServer redis = RedisServer.newRedisServer().port(portaRedis).setting("bind 127.0.0.1").build();
        redis.start();
        System.out.println("[INFRA] Redis embarcado em redis://localhost:" + portaRedis);

        TransitionWalker.ReachedState<RunningMongodProcess> mongo = Mongod.instance()
                .withNet(Start.to(Net.class).initializedWith(Net.of("127.0.0.1", portaMongo, false)))
                .start(Version.Main.V7_0);
        System.out.println("[INFRA] MongoDB embarcado em mongodb://localhost:" + portaMongo);
        System.out.println("[INFRA] Pronto. Ctrl+C para encerrar.");

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            mongo.close();
            try {
                redis.stop();
            } catch (Exception ignored) {
                // encerrando
            }
        }));
        Thread.currentThread().join();
    }
}
