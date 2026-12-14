package com.grupo06.cajaahorro.dto.validacion;

import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

/** Solo los literales JSON true y false expresan confirmación o resumen. */
public class ConfirmacionExplicita extends ValueDeserializer<Boolean> {
    @Override
    public Boolean deserialize(JsonParser entrada, DeserializationContext contexto) {
        return entrada.getBooleanValue();
    }
}
