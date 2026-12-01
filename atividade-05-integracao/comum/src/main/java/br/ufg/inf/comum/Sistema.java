package br.ufg.inf.comum;

/** Sistemas participantes da integração. */
public enum Sistema {
    /** Módulo 1 - Sistema de Vendas, persistência relacional (ORM: ORMLite + SQLite). */
    VENDAS,
    /** Módulo 2 - Sistema de CRM, persistência documental (ODM: Morphia + MongoDB). */
    CRM;

    /** Na integração ponto a ponto entre dois sistemas, o destino é sempre "o outro". */
    public Sistema outro() {
        return this == VENDAS ? CRM : VENDAS;
    }
}
