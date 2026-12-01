package br.ufg.inf.integrador;

import de.flapdoodle.embed.mongo.commands.ServerAddress;
import de.flapdoodle.embed.mongo.distribution.Version;
import de.flapdoodle.embed.mongo.transitions.Mongod;
import de.flapdoodle.embed.mongo.transitions.RunningMongodProcess;
import de.flapdoodle.reverse.TransitionWalker;

/**
 * MongoDB real (binário oficial) iniciado sob demanda para os testes, porta aleatória.
 * Na primeira execução o flapdoodle baixa a distribuição para ~/.embedmongo.
 */
public final class MongoEmbarcado {

    private static TransitionWalker.ReachedState<RunningMongodProcess> instancia;

    private MongoEmbarcado() {
    }

    public static synchronized String url() {
        if (instancia == null) {
            instancia = Mongod.instance().start(Version.Main.V7_0);
            Runtime.getRuntime().addShutdownHook(new Thread(instancia::close));
        }
        ServerAddress endereco = instancia.current().getServerAddress();
        return "mongodb://" + endereco.getHost() + ":" + endereco.getPort();
    }
}
