package br.ufg.inf.comum;

/**
 * Porta de saída das camadas de persistência: quem publica os eventos CRUD.
 *
 * <p>Em produção a implementação é {@link PublicadorRedis}; nos testes basta uma
 * lambda (ex.: {@code eventos::add}). Quando o repositório recebe {@code null},
 * nenhum evento é publicado - é assim que o integrador grava nos sistemas sem
 * gerar eco (loop infinito de sincronização).</p>
 */
@FunctionalInterface
public interface PublicadorEventos {
    void publicar(EventoCrud evento);
}
