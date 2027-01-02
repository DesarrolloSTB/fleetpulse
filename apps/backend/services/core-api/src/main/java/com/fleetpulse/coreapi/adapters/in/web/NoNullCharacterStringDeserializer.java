package com.fleetpulse.coreapi.adapters.in.web;

import org.springframework.boot.jackson.JacksonComponent;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.deser.jdk.StringDeserializer;
import tools.jackson.databind.exc.MismatchedInputException;

/** Rejects U+0000 in JSON strings so invalid PostgreSQL UTF-8 text fails as 400 VALIDATION_ERROR. */
@JacksonComponent
class NoNullCharacterStringDeserializer extends StringDeserializer {

    @Override
    public String deserialize(JsonParser p, DeserializationContext ctxt) throws JacksonException {
        String value = super.deserialize(p, ctxt);
        if (value != null && value.indexOf('\0') >= 0) {
            throw MismatchedInputException.from(p, String.class, "Text must not contain null characters");
        }
        return value;
    }
}
