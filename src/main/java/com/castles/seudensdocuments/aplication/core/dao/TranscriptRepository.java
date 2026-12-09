package com.castles.seudensdocuments.aplication.core.dao;

import com.castles.seudensdocuments.aplication.core.model.Transcript;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TranscriptRepository extends JpaRepository<Transcript, Long> {
}
