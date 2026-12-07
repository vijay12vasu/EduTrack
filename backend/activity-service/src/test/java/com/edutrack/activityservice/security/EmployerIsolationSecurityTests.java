package com.edutrack.activityservice.security;

import static org.hamcrest.Matchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Date;
import java.util.List;
import java.util.Optional;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.edutrack.activityservice.domain.Activity;
import com.edutrack.activityservice.domain.ActivityStatus;
import com.edutrack.activityservice.repository.ActivityRepository;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

@SpringBootTest
@AutoConfigureMockMvc
class EmployerIsolationSecurityTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtProperties jwtProperties;

    @MockitoBean
    private ActivityRepository activityRepository;

    @Test
    void employerIsStrictlyBlockedFromAdminVerificationAndStudentAiEndpoints() throws Exception {
        String employerJwt = tokenFor("emp-1", "recruiter@corp.test", "Recruiter", "EMPLOYER");

        mockMvc.perform(get("/api/activities/admin")
                        .header("Authorization", "Bearer " + employerJwt))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/activities/admin/summary")
                        .header("Authorization", "Bearer " + employerJwt))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/activities/verification/pending")
                        .header("Authorization", "Bearer " + employerJwt))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/activities/ai/score/private-student-id")
                        .header("Authorization", "Bearer " + employerJwt))
                .andExpect(status().isForbidden());
    }

    @Test
    void employerProfileEndpointsReturnVerifiedOnlyWithZeroPii() throws Exception {
        String employerJwt = tokenFor("emp-1", "recruiter@corp.test", "Recruiter", "EMPLOYER");
        Activity verified = Activity.builder()
                .id("verified-act-1")
                .studentId("secret-student-id-999")
                .studentName("Alice Verified")
                .studentEmail("alice.private@college.edu")
                .title("National Hackathon")
                .category("Technical")
                .activityDate(LocalDate.of(2026, 10, 1))
                .certificateReference("12345678-1234-1234-1234-123456789abc.pdf")
                .status(ActivityStatus.VERIFIED)
                .build();

        when(activityRepository.findByStatus(ActivityStatus.VERIFIED)).thenReturn(List.of(verified));
        when(activityRepository.findById("verified-act-1")).thenReturn(Optional.of(verified));
        when(activityRepository.findByStudentIdAndStatus("secret-student-id-999", ActivityStatus.VERIFIED))
                .thenReturn(List.of(verified));

        mockMvc.perform(get("/api/activities/employer/profiles")
                        .header("Authorization", "Bearer " + employerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].profileReference").value("verified-act-1"))
                .andExpect(jsonPath("$[0].fullName").value("Alice Verified"))
                .andExpect(content().string(not(containsString("secret-student-id-999"))))
                .andExpect(content().string(not(containsString("alice.private@college.edu"))));

        mockMvc.perform(get("/api/activities/employer/profiles/verified-act-1")
                        .header("Authorization", "Bearer " + employerJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Alice Verified"))
                .andExpect(jsonPath("$.verifiedAchievements[0].status").value("VERIFIED"))
                .andExpect(content().string(not(containsString("secret-student-id-999"))))
                .andExpect(content().string(not(containsString("alice.private@college.edu"))));
    }

    private String tokenFor(String id, String email, String fullName, String role) {
        SecretKey key = Keys.hmacShaKeyFor(jwtProperties.secret().getBytes(StandardCharsets.UTF_8));
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(id)
                .claim("email", email)
                .claim("fullName", fullName)
                .claim("role", role)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(300)))
                .signWith(key)
                .compact();
    }
}
