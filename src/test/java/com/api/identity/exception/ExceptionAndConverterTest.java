package com.api.identity.exception;

import com.api.identity.convert.EncryptConverter;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ExceptionAndConverterTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void appExceptionUsesErrorCode() {
        var response = handler.handleException(new AppException(ErrorCode.USER_NOT_FOUND));

        assertThat(response.getStatusCode().value()).isEqualTo(404);
        assertThat(response.getBody().getCode()).isEqualTo(1007);
    }

    @Test
    void genericExceptionReturns400WithRawMessage() {
        var response = handler.handleException(new RuntimeException("boom"));

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody().getCode()).isEqualTo(9999);
        assertThat(response.getBody().getMessage()).isEqualTo("boom");
    }

    @Test
    void converterRoundTripAndNull() {
        var converter = new EncryptConverter();

        assertThat(converter.convertToDatabaseColumn("abc")).isEqualTo("YWJj");
        assertThat(converter.convertToEntityAttribute(converter.convertToDatabaseColumn("Trần Hữu")))
                .isEqualTo("Trần Hữu");
        assertThat(converter.convertToDatabaseColumn(null)).isNull();
        assertThat(converter.convertToEntityAttribute(null)).isNull();
    }
}