package com.controlerotina.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

public class CamposIncompativeisHabitoException extends ErrorResponseException {

    public CamposIncompativeisHabitoException(String detail) {
        super(HttpStatus.BAD_REQUEST);
        getBody().setTitle("Campos incompatíveis com o tipo do hábito");
        getBody().setDetail(detail);
    }
}
