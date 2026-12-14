package com.grupo06.cajaahorro.dto.validacion;

import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

/** Evita truncar identificadores fraccionarios al elegir un tipo o una cuenta contable. */
public class EnteroFinanciero extends ValueDeserializer<Integer> {
    @Override
    public Integer deserialize(JsonParser entrada, DeserializationContext contexto) {
        if (!entrada.isExpectedNumberIntToken()) {
            return contexto.reportInputMismatch(Integer.class, "Se requiere un identificador entero");
        }
        return entrada.getIntValue();
    }
}
