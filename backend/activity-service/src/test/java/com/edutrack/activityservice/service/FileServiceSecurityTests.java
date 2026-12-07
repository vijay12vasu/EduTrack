package com.edutrack.activityservice.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import com.edutrack.activityservice.domain.StoredFile;
import com.edutrack.activityservice.repository.StoredFileRepository;

class FileServiceSecurityTests {

    @TempDir
    Path temporaryDirectory;

    private StoredFileRepository storedFileRepository;
    private FileService fileService;

    @BeforeEach
    void setUp() {
        storedFileRepository = mock(StoredFileRepository.class);
        fileService = new FileService(temporaryDirectory.toString(), storedFileRepository);
        fileService.init();
    }

    @Test
    void storesAnUploadWithItsOwnerAndAllowsAContainedDownload() throws Exception {
        when(storedFileRepository.save(any(StoredFile.class))).thenAnswer(call -> call.getArgument(0));
        when(storedFileRepository.findById(anyString())).thenAnswer(call ->
                Optional.of(new StoredFile(call.getArgument(0), "student-1")));
        MockMultipartFile upload = new MockMultipartFile("file", "award.pdf", "application/pdf", new byte[]{1, 2, 3});

        String fileId = fileService.storeFile(upload, "student-1");

        assertNotNull(fileService.getFile(fileId));
        assertTrue(fileService.isOwnedBy(fileId, "student-1"));
        assertFalse(fileService.isOwnedBy(fileId, "student-2"));
        verify(storedFileRepository).save(argThat(file -> fileId.equals(file.getId()) && "student-1".equals(file.getOwnerId())));
    }

    @Test
    void rejectsTraversalMalformedAndMissingIdentifiers() throws Exception {
        Path outsideFile = temporaryDirectory.getParent().resolve("outside.txt");
        Files.writeString(outsideFile, "not a certificate");
        try {
            assertNull(fileService.getFile("../outside.txt"));
            assertNull(fileService.getFile(outsideFile.toString()));
            assertNull(fileService.getFile("12345678-1234-1234-1234-123456789abc.pdf"));
        } finally {
            Files.deleteIfExists(outsideFile);
        }
    }

    @Test
    void rejectsUploadsWithoutAnOwner() {
        MockMultipartFile upload = new MockMultipartFile("file", "award.pdf", "application/pdf", new byte[]{1});
        assertThrows(IllegalArgumentException.class, () -> fileService.storeFile(upload, " "));
        verifyNoInteractions(storedFileRepository);
    }

    @Test
    void safelyReturnsMissingForAWellFormedButAbsentIdentifier() {
        assertNull(fileService.getFile("12345678-1234-1234-1234-123456789abc.pdf"));
    }
}
