package com.controlerotina.auth.entity;

/** Por que o refresh foi revogado. Nulo = registro anterior à coluna; o refresh segue o comportamento antigo. */
public enum MotivoRevogacao {
    ROTACAO,
    LOGOUT,
    MANUAL,
    REUSO,
    SENHA
}
