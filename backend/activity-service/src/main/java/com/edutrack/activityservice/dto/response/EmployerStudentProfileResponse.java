package com.edutrack.activityservice.dto.response;

import java.util.List;

import com.edutrack.activityservice.domain.Activity;

/** Employer-visible profile limited to achievements that have been verified. */
public record EmployerStudentProfileResponse(
        String fullName,
        List<PublicActivityResponse> verifiedAchievements
) {
    public static EmployerStudentProfileResponse from(List<Activity> activities) {
        String name = activities.isEmpty() ? "" : activities.getFirst().getStudentName();
        return new EmployerStudentProfileResponse(
                name,
                activities.stream().map(PublicActivityResponse::from).toList()
        );
    }
}
