package br.ufg.inf.comum;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.UUID;

/**
 * Mensagem de Evento (Event Message - EIP) publicada no canal Pub/Sub sempre que
 * um sistema conclui uma operação de escrita em sua camada de persistência.
 *
 * <p>Este é o único contrato compartilhado entre os sistemas: eles não conhecem o
 * modelo de dados uns dos outros, apenas este envelope. O campo {@code dados} leva
 * a entidade no formato <b>nativo</b> do sistema de origem; quem traduz é o integrador.</p>
 *
 * <pre>
 * {
 *   "idEvento"  : "6f1c...",            // UUID, usado pelo Receptor Idempotente
 *   "origem"    : "VENDAS",             // sistema que produziu o evento
 *   "entidade"  : "Cliente",            // nome da entidade no sistema de origem
 *   "operacao"  : "CREATE",             // CREATE | UPDATE | DELETE
 *   "idOrigem"  : "1",                  // identificador local na origem
 *   "dados"     : { ...entidade... },   // objeto serializado em JSON
 *   "timestamp" : "2026-12-01T22:10:00Z"
 * }
 * </pre>
 */
public class EventoCrud {

    private String idEvento;
    private Sistema origem;
    private String entidade;
    private Operacao operacao;
    private String idOrigem;
    private JsonNode dados;
    private String timestamp;

    public EventoCrud() {
    }

    public static EventoCrud novo(Sistema origem, String entidade, Operacao operacao,
                                  String idOrigem, JsonNode dados) {
        EventoCrud evento = new EventoCrud();
        evento.idEvento = UUID.randomUUID().toString();
        evento.origem = origem;
        evento.entidade = entidade;
        evento.operacao = operacao;
        evento.idOrigem = idOrigem;
        evento.dados = dados;
        evento.timestamp = Instant.now().toString();
        return evento;
    }

    public String getIdEvento() { return idEvento; }
    public void setIdEvento(String idEvento) { this.idEvento = idEvento; }

    public Sistema getOrigem() { return origem; }
    public void setOrigem(Sistema origem) { this.origem = origem; }

    public String getEntidade() { return entidade; }
    public void setEntidade(String entidade) { this.entidade = entidade; }

    public Operacao getOperacao() { return operacao; }
    public void setOperacao(Operacao operacao) { this.operacao = operacao; }

    public String getIdOrigem() { return idOrigem; }
    public void setIdOrigem(String idOrigem) { this.idOrigem = idOrigem; }

    public JsonNode getDados() { return dados; }
    public void setDados(JsonNode dados) { this.dados = dados; }

    public String getTimestamp() { return timestamp; }
    public void setTimestamp(String timestamp) { this.timestamp = timestamp; }

    public String paraJson() {
        return Json.escrever(this);
    }

    @Override
    public String toString() {
        return operacao + " " + entidade + "#" + idOrigem + " (origem " + origem + ", evento " + idEvento + ")";
    }
}
