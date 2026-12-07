package com.edutrack.activityservice.dto.response;

import com.edutrack.activityservice.domain.Activity;

/** Public employer-facing profile index. The reference is a verified activity id, not a user id. */
public record EmployerStudentSummaryResponse(
        String profileReference,
        String fullName,
        long verifiedActivityCount
) {
    public static EmployerStudentSummaryResponse from(Activity firstVerifiedActivity, long count) {
        return new EmployerStudentSummaryResponse(
                firstVerifiedActivity.getId(),
                firstVerifiedActivity.getStudentName(),
                count
        );
    }
}
