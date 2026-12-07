package com.edutrack.activityservice.repository;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.edutrack.activityservice.domain.StoredFile;

public interface StoredFileRepository extends MongoRepository<StoredFile, String> {
}
