package com.fleetpulse.coreapi.application.usecase;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class RequireMainAdminUseCaseTest {

    @Test
    void allowsMainAdminAndRejectsSecondAdmin() {
        var useCase = new RequireMainAdminUseCase("main-admin"::equals);

        assertThatCode(() -> useCase.require("main-admin")).doesNotThrowAnyException();
        assertThatThrownBy(() -> useCase.require("second-admin"))
                .isInstanceOf(MainAdminRequiredException.class)
                .hasMessage("MAIN_ADMIN_REQUIRED");
    }
}
