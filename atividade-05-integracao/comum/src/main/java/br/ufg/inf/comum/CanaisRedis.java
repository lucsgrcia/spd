package br.ufg.inf.comum;

/** Nomes dos canais e chaves Redis usados pela solução. */
public final class CanaisRedis {

    /** Canal Pub/Sub (Publish-Subscribe Channel - EIP) onde trafegam os eventos CRUD. */
    public static final String EVENTOS = "crud-eventos";

    /** Lista Redis usada como Dead Letter Channel: mensagens que falharam definitivamente. */
    public static final String DEAD_LETTER = "crud-eventos:dlq";

    private CanaisRedis() {
    }
}
