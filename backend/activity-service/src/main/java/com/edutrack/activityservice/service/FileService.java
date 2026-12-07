package com.edutrack.activityservice.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.edutrack.activityservice.domain.StoredFile;
import com.edutrack.activityservice.repository.StoredFileRepository;

import jakarta.annotation.PostConstruct;

@Service
public class FileService {

    private static final Pattern FILE_ID_PATTERN = Pattern.compile(
            "(?i)^[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}\\.(?:pdf|jpe?g|png)$");

    private final Path configuredUploadDirectory;
    private final StoredFileRepository storedFileRepository;
    private Path fileStorageLocation;

    public FileService(@Value("${file.upload-dir:uploads}") String uploadDir,
                       StoredFileRepository storedFileRepository) {
        this.configuredUploadDirectory = Paths.get(uploadDir).toAbsolutePath().normalize();
        this.storedFileRepository = storedFileRepository;
    }

    @PostConstruct
    public void init() {
        this.fileStorageLocation = configuredUploadDirectory;
        try {
            Files.createDirectories(this.fileStorageLocation);
            this.fileStorageLocation = this.fileStorageLocation.toRealPath();
        } catch (Exception ex) {
            throw new RuntimeException("Could not create the directory where the uploaded files will be stored.", ex);
        }
    }

    public String storeFile(MultipartFile file, String userId) throws IOException {
        if (userId == null || userId.isBlank()) {
            throw new IllegalArgumentException("An authenticated file owner is required.");
        }
        String originalName = file.getOriginalFilename();
        String extension = null;
        if (originalName != null && originalName.lastIndexOf('.') > 0) {
            extension = originalName.substring(originalName.lastIndexOf('.') + 1).toLowerCase(java.util.Locale.ROOT);
        }
        if (extension == null || !java.util.Set.of("pdf", "jpg", "jpeg", "png").contains(extension)) {
            throw new IllegalArgumentException("Unsupported file extension.");
        }

        String fileName = UUID.randomUUID() + "." + extension;
        Path targetLocation = resolveSafePath(fileName);

        Files.copy(file.getInputStream(), targetLocation, StandardCopyOption.REPLACE_EXISTING);
        try {
            storedFileRepository.save(new StoredFile(fileName, userId));
            return fileName;
        } catch (RuntimeException ex) {
            Files.deleteIfExists(targetLocation);
            throw ex;
        }
    }

    public Resource getFile(String fileName) {
        try {
            Path filePath = resolveSafePath(fileName);
            filePath = filePath.toRealPath();
            if (!filePath.startsWith(fileStorageLocation)) {
                return null;
            }
            if (!Files.isRegularFile(filePath)) {
                return null;
            }
            Resource resource = new UrlResource(filePath.toUri());
            if (resource.exists() && resource.isReadable()) {
                return resource;
            } else {
                return null;
            }
        } catch (Exception ex) {
            return null;
        }
    }

    public boolean isOwnedBy(String fileName, String userId) {
        if (userId == null) {
            return false;
        }
        return findOwnerId(fileName)
                .filter(userId::equals)
                .isPresent();
    }

    public Optional<String> findOwnerId(String fileName) {
        if (!isValidFileId(fileName)) {
            return Optional.empty();
        }
        return storedFileRepository.findById(fileName).map(StoredFile::getOwnerId);
    }

    private Path resolveSafePath(String fileName) {
        if (!isValidFileId(fileName)) {
            throw new IllegalArgumentException("Invalid file identifier.");
        }
        Path resolved = fileStorageLocation.resolve(fileName).normalize();
        if (!resolved.startsWith(fileStorageLocation)) {
            throw new IllegalArgumentException("Invalid file identifier.");
        }
        return resolved;
    }

    private boolean isValidFileId(String fileName) {
        return fileName != null && FILE_ID_PATTERN.matcher(fileName).matches();
    }
}
