package com.controlerotina.objetivo.dto;

import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ValueDeserializer;

/**
 * Lê só números inteiros. Fração, texto ou número grande demais viram 0, que a validação recusa com o
 * erro do próprio campo (o padrão do Jackson truncaria {@code 1.5} para 1).
 */
public class InteiroEstrito extends ValueDeserializer<Integer> {

    @Override
    public Integer deserialize(JsonParser p, DeserializationContext ctxt) throws JacksonException {
        JsonNode valor = p.readValueAsTree();
        return valor.isIntegralNumber() && valor.canConvertToInt() ? valor.intValue() : 0;
    }
}
