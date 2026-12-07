package com.edutrack.activityservice.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.edutrack.activityservice.domain.Activity;
import com.edutrack.activityservice.domain.ActivityStatus;
import com.edutrack.activityservice.domain.StoredFile;
import com.edutrack.activityservice.dto.request.CreateActivityRequest;
import com.edutrack.activityservice.exception.ActivityNotFoundException;
import com.edutrack.activityservice.exception.ForbiddenActivityActionException;
import com.edutrack.activityservice.repository.ActivityRepository;
import com.edutrack.activityservice.repository.StoredFileRepository;
import com.edutrack.activityservice.security.AuthenticatedUser;

class ActivitySecurityTests {

    private ActivityRepository activityRepository;
    private StoredFileRepository storedFileRepository;
    private ActivityService activityService;

    @BeforeEach
    void setUp() {
        activityRepository = mock(ActivityRepository.class);
        storedFileRepository = mock(StoredFileRepository.class);
        activityService = new ActivityService(activityRepository, storedFileRepository);
    }

    @Test
    void studentCannotAttachAnotherUsersUpload() {
        String fileId = "12345678-1234-1234-1234-123456789abc.pdf";
        when(storedFileRepository.findById(fileId)).thenReturn(Optional.of(new StoredFile(fileId, "student-2")));
        var request = new CreateActivityRequest("Award", "Sports", LocalDate.now(), "", fileId);

        assertThrows(ForbiddenActivityActionException.class,
                () -> activityService.create(request, new AuthenticatedUser("student-1", "s@example.test", "S", "STUDENT")));
        verify(activityRepository, never()).save(any(Activity.class));
    }

    @Test
    void studentCanSubmitAnUploadOwnedByThem() {
        String fileId = "12345678-1234-1234-1234-123456789abc.pdf";
        when(storedFileRepository.findById(fileId)).thenReturn(Optional.of(new StoredFile(fileId, "student-1")));
        when(activityRepository.existsByStudentIdAndTitleAndCategory("student-1", "Award", "Sports")).thenReturn(false);
        when(activityRepository.save(any(Activity.class))).thenAnswer(call -> call.getArgument(0));
        var request = new CreateActivityRequest("Award", "Sports", LocalDate.now(), "", fileId);

        Activity created = activityService.create(request,
                new AuthenticatedUser("student-1", "s@example.test", "S", "STUDENT"));

        assertEquals("student-1", created.getStudentId());
        assertEquals(fileId, created.getCertificateReference());
        assertEquals(ActivityStatus.PENDING, created.getStatus());
    }

    @Test
    void employerProfileRequiresAVerifiedActivityAndReturnsOnlyVerifiedRecords() {
        Activity verified = activity("activity-1", "private-user-id", ActivityStatus.VERIFIED);
        when(activityRepository.findById("activity-1")).thenReturn(Optional.of(verified));
        when(activityRepository.findById("pending-id"))
                .thenReturn(Optional.of(activity("pending-id", "private-user-id", ActivityStatus.PENDING)));
        when(activityRepository.findByStudentIdAndStatus("private-user-id", ActivityStatus.VERIFIED))
                .thenReturn(List.of(verified));

        var profile = activityService.findEmployerProfile("activity-1");

        assertEquals("Student Name", profile.fullName());
        assertEquals(1, profile.verifiedAchievements().size());
        assertFalse(profile.toString().contains("private-user-id"));
        assertThrows(ActivityNotFoundException.class, () -> activityService.findEmployerProfile("pending-id"));
    }

    private Activity activity(String id, String studentId, ActivityStatus status) {
        return Activity.builder()
                .id(id)
                .studentId(studentId)
                .studentName("Student Name")
                .studentEmail("private@example.test")
                .title("Verified achievement")
                .category("Research")
                .activityDate(LocalDate.now())
                .certificateReference("12345678-1234-1234-1234-123456789abc.pdf")
                .status(status)
                .build();
    }
}
