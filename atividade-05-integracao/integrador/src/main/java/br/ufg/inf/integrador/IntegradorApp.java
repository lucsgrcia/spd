package br.ufg.inf.integrador;

import br.ufg.inf.comum.CanaisRedis;
import br.ufg.inf.integrador.canonico.ArmazemCanonico;
import br.ufg.inf.integrador.dlq.DeadLetterRedis;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.CountDownLatch;

/**
 * Ponto de entrada do integrador (Módulo 3).
 *
 * <pre>
 * java -jar integrador/target/integrador.jar              # inicia o integrador
 * java -jar integrador/target/integrador.jar canonico     # mostra modelo canônico + mapeamento de ids
 * java -jar integrador/target/integrador.jar dlq          # lista o Dead Letter Channel (Redis)
 * </pre>
 */
public class IntegradorApp {

    private static final Logger log = LoggerFactory.getLogger(IntegradorApp.class);

    public static void main(String[] args) throws Exception {
        ConfiguracaoIntegrador config = ConfiguracaoIntegrador.doAmbiente();
        String comando = args.length == 0 ? "executar" : args[0];
        switch (comando) {
            case "executar" -> executar(config);
            case "canonico" -> mostrarCanonico(config);
            case "dlq" -> mostrarDeadLetter(config);
            default -> System.out.println("uso: integrador.jar [executar | canonico | dlq]");
        }
    }

    private static void executar(ConfiguracaoIntegrador config) throws Exception {
        log.info("Iniciando integrador: redis={}, canal={}, mongo={}/{}, vendas={}, canonico={}",
                config.redisUrl(), config.canal(), config.mongoUrl(), config.mongoBanco(),
                config.arquivoVendas(), config.arquivoIntegrador());

        DeadLetterRedis deadLetter = new DeadLetterRedis(config.redisUrl(), CanaisRedis.DEAD_LETTER);
        Integrador integrador = new Integrador(config, deadLetter).iniciar();
        log.info("Integrador pronto. Aguardando eventos (Ctrl+C para encerrar)...");

        CountDownLatch fim = new CountDownLatch(1);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            log.info("Encerrando integrador...");
            integrador.close();
            deadLetter.close();
            fim.countDown();
        }));
        fim.await();
    }

    private static void mostrarCanonico(ConfiguracaoIntegrador config) {
        try (ArmazemCanonico armazem = new ArmazemCanonico(config.arquivoIntegrador())) {
            System.out.println("[INTEGRADOR] Modelo canônico (tabela cliente_canonico):");
            armazem.listarCanonicos().forEach(c -> System.out.println("  " + c));
            System.out.println("[INTEGRADOR] Mapeamento de identificadores (tabela mapeamento_id):");
            armazem.listarMapeamentos().forEach(m -> System.out.println("  " + m));
        }
    }

    private static void mostrarDeadLetter(ConfiguracaoIntegrador config) {
        try (DeadLetterRedis deadLetter = new DeadLetterRedis(config.redisUrl(), CanaisRedis.DEAD_LETTER)) {
            var registros = deadLetter.listar();
            System.out.println("[INTEGRADOR] " + registros.size() + " mensagem(ns) na lista Redis '"
                    + CanaisRedis.DEAD_LETTER + "':");
            registros.forEach(r -> System.out.println("  " + r));
        }
    }
}
