package com.dgi.recouvrement.repository;

import com.dgi.recouvrement.entity.AffectationContribuable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AffectationContribuableRepository extends JpaRepository<AffectationContribuable, Long> {

    List<AffectationContribuable> findByContribuableNifOrderByDateChangementDesc(String nif);

    /** Journal de tous les changements, du plus récent au plus ancien (contrôle par la hiérarchie). */
    List<AffectationContribuable> findTop200ByOrderByDateChangementDesc();
}
