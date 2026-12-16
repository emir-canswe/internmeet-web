package com.internmeet.web.common;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;

/** Bir işlemin beklenen iş kuralı hatasıyla reddedildiğini doğrular. */
public final class DomainAssertions {

    private DomainAssertions() {
    }

    public static void assertViolates(ErrorCode expected, ThrowingCallable action) {
        assertThatThrownBy(action)
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).getCode())
                .isEqualTo(expected);
    }
}
