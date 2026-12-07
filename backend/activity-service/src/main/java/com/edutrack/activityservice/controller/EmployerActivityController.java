package com.edutrack.activityservice.controller;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.edutrack.activityservice.dto.response.EmployerStudentProfileResponse;
import com.edutrack.activityservice.dto.response.EmployerStudentSummaryResponse;
import com.edutrack.activityservice.service.AiService;
import com.edutrack.activityservice.service.ActivityService;

@RestController
@RequestMapping("/api/activities/employer")
@PreAuthorize("hasAuthority('ROLE_EMPLOYER')")
public class EmployerActivityController {

    private final ActivityService activityService;
    private final AiService aiService;

    public EmployerActivityController(ActivityService activityService, AiService aiService) {
        this.activityService = activityService;
        this.aiService = aiService;
    }

    @GetMapping("/profiles")
    public List<EmployerStudentSummaryResponse> findVerifiedProfiles() {
        return activityService.findEmployerProfiles();
    }

    @GetMapping("/profiles/{profileReference}")
    public EmployerStudentProfileResponse findVerifiedProfile(@PathVariable String profileReference) {
        return activityService.findEmployerProfile(profileReference);
    }

    @GetMapping("/profiles/{profileReference}/score")
    public AiService.AiScoreResponse findVerifiedProfileScore(@PathVariable String profileReference) {
        String studentId = activityService.findVerifiedStudentIdForEmployer(profileReference);
        return aiService.generateScoreForStudent(studentId);
    }
}
