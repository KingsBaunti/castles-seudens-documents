package com.castles.seudensdocuments.aplication.core.dao;

import com.castles.seudensdocuments.aplication.core.model.Passport;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PassportRepository extends JpaRepository<Passport, Long> {

}
