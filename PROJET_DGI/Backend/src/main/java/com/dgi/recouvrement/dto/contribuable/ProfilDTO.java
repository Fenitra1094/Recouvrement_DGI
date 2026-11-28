package com.dgi.recouvrement.dto.contribuable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Fiche du contribuable telle que la DGI la connaît (lecture seule, sauf le mot de passe). */
public record ProfilDTO(
        String nif,
        String raisonSociale,
        String statutCode,
        String statutLibelle,
        String regimeCode,
        String regimeLibelle,
        String regimeDescription,
        BigDecimal chiffreAffairesAnnuel,
        String email,
        String telephone,
        String adresse,
        CentreDTO centre,
        List<AssujettissementDTO> assujettissements
) {
    public record CentreDTO(String code, String nom, String type, String region, String adresse) {}

    public record AssujettissementDTO(String code, String libelle, String periodicite,
                                      LocalDate dateDebut, LocalDate dateFin, boolean actif, String echeance,
                                      String etat) {}   // EN_COURS, A_VENIR, TERMINE, ANNULE
}
