package com.dgi.recouvrement.dto.dgi;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Régime, assujettissements et journal des changements d'un contribuable (écran DGI). */
public record DossierFiscalDTO(
        String nif,
        String raisonSociale,
        String statutCode,
        String statutLibelle,
        String regimeCode,
        String regimeLibelle,
        String centreCode,
        String centreNom,
        BigDecimal chiffreAffairesAnnuel,
        BigDecimal seuilChiffreAffaires,
        String centreNiveau,          // CF, SRE ou DGE
        String niveauSelonCa,         // centre attendu d'après le CA annuel
        BigDecimal seuilCentreSre,
        BigDecimal seuilCentreDge,
        List<CentreDTO> centres,      // centres ouverts (transfert par le chef de centre)
        List<AssujettissementDTO> assujettissements,
        List<MouvementDTO> mouvements
) {
    public record CentreDTO(String code, String nom, String niveau, String region) {}

    /** etat : EN_COURS, A_VENIR, TERMINE, ANNULE ; liéAuRegime : IS, IR, TVA (changent avec le régime) */
    public record AssujettissementDTO(Integer id, String code, String libelle, String periodicite,
                                      LocalDate dateDebut, LocalDate dateFin, String etat, boolean lieAuRegime) {}

    /** origine : déduite du type d'opération (AUTOMATIQUE ou CHEF_CENTRE), elle n'est pas stockée. */
    public record MouvementDTO(Long id, LocalDateTime dateChangement, String typeOperation, String typeOperationLibelle,
                               String origine, LocalDate dateEffet, String nif, String raisonSociale,
                               String ancienRegime, String nouveauRegime, String impot,
                               String motif, String referenceDossier,
                               String ancienCentre, String nouveauCentre,
                               String agentMatricule, String agentNom) {}
}
