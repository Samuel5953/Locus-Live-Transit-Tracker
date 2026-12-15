package com.smartbus.server.shared.validation;

import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DateValidationTest {

    @Test
    void rejectsAbsurdYearsAcrossAllDomainValidators() {
        LocalDate year9999 = LocalDate.of(9999, 12, 31);
        LocalDate year1800 = LocalDate.of(1800, 1, 1);
        LocalDate yesterday = LocalDate.now(ZoneOffset.UTC).minusDays(1);

        assertValidationError(() -> DateValidation.validateDriverBirthDate(year9999));
        assertValidationError(() -> DateValidation.validateDriverBirthDate(year1800));
        assertValidationError(() -> DateValidation.validateDriverJoiningDate(year9999, LocalDate.of(1995, 1, 1)));
        assertValidationError(() -> DateValidation.validateDriverJoiningDate(year1800, LocalDate.of(1995, 1, 1)));
        assertValidationError(() -> DateValidation.validateTripServiceDate(year9999));
        assertValidationError(() -> DateValidation.validateTripServiceDate(year1800));
        assertValidationError(() -> DateValidation.validateTripServiceDate(yesterday));
        assertValidationError(() -> DateValidation.validateSearchDate(year9999));
        assertValidationError(() -> DateValidation.validateSearchDate(year1800));
        assertValidationError(() -> DateValidation.validateSearchDate(yesterday));
        assertValidationError(() -> DateValidation.validateAnalyticsRange(LocalDate.of(2026, 1, 1), year9999));
        assertValidationError(() -> DateValidation.validateAnalyticsRange(year1800, LocalDate.of(2026, 1, 1)));
        assertValidationError(() -> DateValidation.validateDisruptionWindow(
                Instant.parse("9999-01-01T00:00:00Z"), null));
        assertValidationError(() -> DateValidation.validateDisruptionWindow(
                Instant.parse("1800-01-01T00:00:00Z"), null));
        assertValidationError(() -> DateValidation.validateDisruptionWindow(
                Instant.now().minusSeconds(3600), null));
        assertValidationError(() -> DateValidation.validateLeaveRange(yesterday, LocalDate.now(ZoneOffset.UTC)));
        assertValidationError(() -> DateValidation.validateLeaveRange(
                LocalDate.now(ZoneOffset.UTC), year9999));
        assertValidationError(() -> DateValidation.validateLeaveRange(
                LocalDate.now(ZoneOffset.UTC).plusDays(5),
                LocalDate.now(ZoneOffset.UTC).plusDays(2)));
    }

    @Test
    void acceptsValidDatesWithinBounds() {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate validDob = today.minusYears(30);

        assertThatCode(() -> {
            DateValidation.validateDriverBirthDate(validDob);
            DateValidation.validateDriverJoiningDate(today, validDob);
            DateValidation.validateTripServiceDate(today.plusDays(7));
            DateValidation.validateSearchDate(today.plusDays(14));
            DateValidation.validateAnalyticsRange(today.minusDays(29), today);
            DateValidation.validateDisruptionWindow(Instant.now().plusSeconds(60), Instant.now().plusSeconds(3600));
            DateValidation.validateLeaveRange(today, today.plusDays(3));
        }).doesNotThrowAnyException();
    }

    private void assertValidationError(Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).code()).isEqualTo(ErrorCode.VALIDATION_FAILED));
    }
}
