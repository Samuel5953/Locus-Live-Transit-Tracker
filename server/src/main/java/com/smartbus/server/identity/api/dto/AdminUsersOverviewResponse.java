package com.smartbus.server.identity.api.dto;

import java.util.List;

public record AdminUsersOverviewResponse(
        long totalUsers,
        long totalCustomers,
        long totalOperators,
        long activeAccounts,
        long pendingOperators,
        long verifiedOperators,
        long rejectedOperators,
        long totalBuses,
        long availableBuses,
        List<AdminUserSummaryResponse> users,
        List<AdminUserSummaryResponse> declinedOperators,
        List<AdminUserSummaryResponse> drivers,
        List<AdminBusSummaryResponse> buses) {
}
