package br.ufg.inf.integrador.dlq;

/** Onde ficam guardadas as mensagens que não puderam ser processadas. */
@FunctionalInterface
public interface DestinoDeadLetter {
    void registrar(String registroJson);
}
