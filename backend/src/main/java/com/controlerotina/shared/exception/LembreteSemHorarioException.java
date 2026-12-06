package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class LembreteSemHorarioException extends ErrorResponseException {

    public LembreteSemHorarioException() {
        super(HttpStatus.BAD_REQUEST);
        getBody().setTitle("Lembrete exige horário preferencial");
        getBody().setDetail("Defina o horário preferencial para usar lembretes.");
    }
}
