package com.fleetpulse.coreapi.adapters.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;

class NoNullCharacterStringDeserializerTest {

    private final JsonMapper json = JsonMapper.builder()
            .addModule(new SimpleModule().addDeserializer(String.class, new NoNullCharacterStringDeserializer()))
            .build();

    @Test
    void keepsCoercionNullAndWhitespaceLikeDefaultStringDeserializer() {
        Sample parsed = json.readValue(
                "{\"text\":\"  Caf\\u00e9 \\uD83D\\uDE9A\\n  \",\"coerced\":123,\"empty\":null}",
                Sample.class);
        assertThat(parsed.text()).isEqualTo("  Caf\u00e9 \uD83D\uDE9A\n  ");
        assertThat(parsed.coerced()).isEqualTo("123");
        assertThat(parsed.empty()).isNull();
    }

    @Test
    void rejectsNullCharacterWithoutRepeatingInputValue() {
        assertThatThrownBy(() -> json.readValue("{\"text\":\"secret\\u0000value\"}", Sample.class))
                .isInstanceOf(JacksonException.class)
                .satisfies(error -> {
                    assertThat(error.getMessage()).doesNotContain("secret");
                    assertThat(error.getMessage()).doesNotContain("value");
                });
    }

    private record Sample(String text, String coerced, String empty) {
    }
}
