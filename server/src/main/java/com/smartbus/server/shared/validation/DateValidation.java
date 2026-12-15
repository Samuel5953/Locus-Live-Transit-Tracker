package com.smartbus.server.shared.validation;

import com.smartbus.common.error.BusinessException;
import com.smartbus.common.error.ErrorCode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

/**
 * Enforces realistic calendar bounds so dates like year 0001 or 9999 are rejected.
 */
public final class DateValidation {

    public static final int MIN_DRIVER_AGE_YEARS = 21;
    public static final int MAX_DRIVER_AGE_YEARS = 100;
    public static final LocalDate MIN_JOINING_DATE = LocalDate.of(1950, 1, 1);
    public static final LocalDate MIN_OPERATIONAL_DATE = LocalDate.of(2020, 1, 1);

    private DateValidation() {
    }

    public static void validateDriverBirthDate(LocalDate dateOfBirth) {
        if (dateOfBirth == null) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "Driver birth date is required");
        }
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate earliest = today.minusYears(MAX_DRIVER_AGE_YEARS);
        LocalDate latest = today.minusYears(MIN_DRIVER_AGE_YEARS);
        if (dateOfBirth.isBefore(earliest)) {
            throw new BusinessException(
                    ErrorCode.VALIDATION_FAILED,
                    "Driver birth date cannot be more than " + MAX_DRIVER_AGE_YEARS + " years ago");
        }
        if (dateOfBirth.isAfter(latest)) {
            throw new BusinessException(
                    ErrorCode.VALIDATION_FAILED,
                    "Driver must be at least " + MIN_DRIVER_AGE_YEARS + " years old");
        }
    }

    public static void validateDriverJoiningDate(LocalDate joiningDate, LocalDate dateOfBirth) {
        if (joiningDate == null) {
            return;
        }
        LocalDate latest = LocalDate.now(ZoneOffset.UTC).plusYears(1);
        if (joiningDate.isBefore(MIN_JOINING_DATE) || joiningDate.isAfter(latest)) {
            throw new BusinessException(
                    ErrorCode.VALIDATION_FAILED,
                    "Joining date must be between 01/01/1950 and 1 year from today");
        }
        if (dateOfBirth != null && joiningDate.isBefore(dateOfBirth.plusYears(18))) {
            throw new BusinessException(
                    ErrorCode.VALIDATION_FAILED,
                    "Joining date cannot be before the driver turned 18");
        }
    }

    public static void validateTripServiceDate(LocalDate serviceDate) {
        if (serviceDate == null) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "Service date is required");
        }
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate latest = today.plusYears(2);
        if (serviceDate.isBefore(today) || serviceDate.isAfter(latest)) {
            throw new BusinessException(
                    ErrorCode.VALIDATION_FAILED,
                    "Service date must be between today and 2 years ahead");
        }
    }

    public static void validateSearchDate(LocalDate date) {
        if (date == null) {
            return;
        }
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate latest = today.plusYears(2);
        if (date.isBefore(today) || date.isAfter(latest)) {
            throw new BusinessException(
                    ErrorCode.VALIDATION_FAILED,
                    "Travel date must be between today and 2 years ahead");
        }
    }

    public static void validateAnalyticsRange(LocalDate start, LocalDate end) {
        LocalDate latest = LocalDate.now(ZoneOffset.UTC).plusYears(1);
        if (start.isBefore(MIN_OPERATIONAL_DATE) || start.isAfter(latest)
                || end.isBefore(MIN_OPERATIONAL_DATE) || end.isAfter(latest)) {
            throw new BusinessException(
                    ErrorCode.VALIDATION_FAILED,
                    "Analytics dates must be between 01/01/2020 and 1 year ahead");
        }
        if (start.isAfter(end)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "Start date must not be after end date");
        }
    }

    public static void validateDisruptionWindow(Instant startsAt, Instant endsAt) {
        Instant minInstant = Instant.now().minusSeconds(300);
        Instant maxInstant = LocalDate.now(ZoneOffset.UTC).plusYears(2).atStartOfDay().toInstant(ZoneOffset.UTC);
        if (startsAt != null && (startsAt.isBefore(minInstant) || startsAt.isAfter(maxInstant))) {
            throw new BusinessException(
                    ErrorCode.VALIDATION_FAILED,
                    "Disruption start time cannot be in the past or more than 2 years ahead");
        }
        if (endsAt != null && (endsAt.isBefore(minInstant) || endsAt.isAfter(maxInstant))) {
            throw new BusinessException(
                    ErrorCode.VALIDATION_FAILED,
                    "Disruption end time cannot be in the past or more than 2 years ahead");
        }
        if (startsAt != null && endsAt != null && endsAt.isBefore(startsAt)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "Disruption end time cannot precede start time");
        }
    }

    public static void validateLeaveRange(LocalDate startDate, LocalDate endDate) {
        if (startDate == null || endDate == null) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "Leave start and end dates are required");
        }
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate latest = today.plusYears(1);
        if (startDate.isBefore(today) || endDate.isAfter(latest)) {
            throw new BusinessException(
                    ErrorCode.VALIDATION_FAILED,
                    "Leave dates must be between today and 1 year ahead");
        }
        if (endDate.isBefore(startDate)) {
            throw new BusinessException(
                    ErrorCode.VALIDATION_FAILED,
                    "Leave end date cannot be before start date");
        }
    }
}
