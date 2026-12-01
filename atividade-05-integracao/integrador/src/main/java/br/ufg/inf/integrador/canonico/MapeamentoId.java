package br.ufg.inf.integrador.canonico;

import br.ufg.inf.comum.Sistema;
import com.j256.ormlite.field.DatabaseField;
import com.j256.ormlite.table.DatabaseTable;

/**
 * Entidade de mapeamento de identificadores: liga o {@code idCanonico} aos ids locais
 * de cada sistema (int no Vendas, ObjectId no CRM). Permite localizar o registro
 * correspondente no destino para atualizar/excluir e torna as operações idempotentes.
 */
@DatabaseTable(tableName = "mapeamento_id")
public class MapeamentoId {

    public static final String COLUNA_VENDAS = "id_vendas";
    public static final String COLUNA_CRM = "id_crm";

    @DatabaseField(id = true)
    private String idCanonico;

    @DatabaseField(columnName = COLUNA_VENDAS, index = true)
    private String idVendas;

    @DatabaseField(columnName = COLUNA_CRM, index = true)
    private String idCrm;

    @DatabaseField
    private String ultimaAtualizacao;

    @DatabaseField
    private String origemUltimaAtualizacao;

    public MapeamentoId() {
    }

    public MapeamentoId(String idCanonico) {
        this.idCanonico = idCanonico;
    }

    public static String coluna(Sistema sistema) {
        return sistema == Sistema.VENDAS ? COLUNA_VENDAS : COLUNA_CRM;
    }

    public String idEm(Sistema sistema) {
        return sistema == Sistema.VENDAS ? idVendas : idCrm;
    }

    public void definirId(Sistema sistema, String id) {
        if (sistema == Sistema.VENDAS) {
            idVendas = id;
        } else {
            idCrm = id;
        }
    }

    public String getIdCanonico() { return idCanonico; }
    public String getIdVendas() { return idVendas; }
    public String getIdCrm() { return idCrm; }

    public String getUltimaAtualizacao() { return ultimaAtualizacao; }
    public void setUltimaAtualizacao(String ultimaAtualizacao) { this.ultimaAtualizacao = ultimaAtualizacao; }

    public String getOrigemUltimaAtualizacao() { return origemUltimaAtualizacao; }
    public void setOrigemUltimaAtualizacao(String origem) { this.origemUltimaAtualizacao = origem; }

    @Override
    public String toString() {
        return String.format("MapeamentoId{idCanonico=%s, idVendas=%s, idCrm=%s, ultimaAtualizacao=%s, origem=%s}",
                idCanonico, idVendas, idCrm, ultimaAtualizacao, origemUltimaAtualizacao);
    }
}
