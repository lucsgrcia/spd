package br.ufg.inf.integrador.processadores;

/**
 * Mensagem que nunca será processada com sucesso (JSON malformado, CPF inválido...).
 * Não adianta reentregar: vai direto para o Dead Letter Channel (Invalid Message Channel - EIP).
 */
public class DadosInvalidosException extends RuntimeException {
    public DadosInvalidosException(String mensagem) {
        super(mensagem);
    }
}
