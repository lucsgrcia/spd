package br.ufg.inf.integrador.dlq;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Dead Letter Channel em memória (usado quando não há Redis, ex.: testes). */
public class DeadLetterEmMemoria implements DestinoDeadLetter {

    private final List<String> registros = new CopyOnWriteArrayList<>();

    @Override
    public void registrar(String registroJson) {
        registros.add(registroJson);
    }

    public List<String> registros() {
        return registros;
    }
}
