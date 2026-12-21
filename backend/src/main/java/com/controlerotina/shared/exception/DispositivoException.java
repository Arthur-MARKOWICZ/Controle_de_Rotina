package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

/** Erros do fluxo de código de dispositivo; o título é o identificador estável para o cliente. */
public class DispositivoException extends ErrorResponseException {

    private DispositivoException(HttpStatus status, String titulo, String detalhe) {
        super(status);
        getBody().setTitle(titulo);
        getBody().setDetail(detalhe);
    }

    public static DispositivoException rotuloInvalido() {
        return new DispositivoException(HttpStatus.BAD_REQUEST, "Rótulo inválido", "O rótulo deve ter até 60 caracteres imprimíveis, sem caracteres de controle.");
    }

    public static DispositivoException codigoNaoEncontrado() {
        return new DispositivoException(HttpStatus.NOT_FOUND, "Código não encontrado", "Código inexistente ou expirado.");
    }

    public static DispositivoException codigoJaDecidido() {
        return new DispositivoException(HttpStatus.CONFLICT, "Código já decidido", "Este código já foi aprovado ou negado.");
    }

    public static DispositivoException codigoJaUtilizado() {
        return new DispositivoException(HttpStatus.CONFLICT, "Código já utilizado", "A sessão deste código já foi entregue.");
    }

    public static DispositivoException autorizacaoNegada() {
        return new DispositivoException(HttpStatus.FORBIDDEN, "Autorização negada", "O usuário negou este código.");
    }

    public static DispositivoException codigoExpirado() {
        return new DispositivoException(HttpStatus.GONE, "Código expirado", "O código expirou. Peça um novo.");
    }

    public static DispositivoException muitasTentativas() {
        return new DispositivoException(HttpStatus.TOO_MANY_REQUESTS, "Muitas tentativas",
                "Consulte no intervalo informado.");
    }

    public static DispositivoException agenteNaoEncontrado() {
        return new DispositivoException(HttpStatus.NOT_FOUND, "Agente não encontrado", "Agente inexistente ou já revogado.");
    }
}
