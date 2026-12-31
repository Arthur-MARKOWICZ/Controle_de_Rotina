package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class HabitoFonteDoAlvoException extends ErrorResponseException {

    public HabitoFonteDoAlvoException() {
        super(HttpStatus.CONFLICT);
        getBody().setTitle("Hábito é a fonte do alvo");
        getBody().setDetail("Mude a fonte do alvo ou remova o alvo na meta antes de desvincular o hábito.");
    }
}
