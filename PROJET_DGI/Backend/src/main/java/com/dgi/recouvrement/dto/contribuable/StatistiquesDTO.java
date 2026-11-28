package com.dgi.recouvrement.dto.contribuable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Statistiques de l'espace contribuable : tout est calculé côté serveur, l'écran ne fait qu'afficher.
 * Une obligation appartient à l'année de sa date limite de paiement.
 */
public record StatistiquesDTO(
        int annee,
        List<Integer> anneesDisponibles,

        // ---- Bilan de l'année ----
        BigDecimal totalDu,              // principal des obligations dont la date limite tombe dans l'année
        BigDecimal totalVerse,           // paiements validés datés de l'année
        BigDecimal penalitesPayees,      // part des versements absorbée par les pénalités (obligations de l'année)
        int tauxReglement,               // % du principal de l'année déjà réglé

        // ---- Ponctualité (obligations de l'année déjà échues) ----
        int obligationsEchues,
        int payeesATemps,
        int payeesEnRetard,
        int nonReglees,
        int nonDeclarees,
        int tauxPonctualite,             // % payées à temps parmi les obligations échues
        Integer delaiMoyenJours,         // >0 : payé en moyenne N jours après la date limite ; <0 : avant

        List<MoisDTO> mois,
        List<ImpotDTO> parImpot,
        CoutAttenteDTO coutAttente,
        List<PrevisionDTO> previsions,
        BigDecimal totalPrevu
) {

    /** Un mois de l'année : charge (dates limites du mois) et versements effectués dans le mois. */
    public record MoisDTO(int mois, BigDecimal du, BigDecimal verse) {}

    /** Charge d'un impôt sur l'année, comparée à l'année précédente. */
    public record ImpotDTO(String code, String libelle, BigDecimal montant, BigDecimal montantAnneePrecedente,
                           Integer evolutionPct, int partPct) {}

    /** Ce que coûte le fait d'attendre : prochaine hausse de pénalité sur chaque obligation non réglée. */
    public record CoutAttenteDTO(BigDecimal resteAPayer, BigDecimal penalitesEnCours, BigDecimal hausseTotale,
                                 LocalDate prochaineHausse, List<LigneCoutDTO> lignes) {}

    public record LigneCoutDTO(String impot, String periode, Integer annee, LocalDate dateLimite, String statut,
                               BigDecimal resteAPayer, BigDecimal hausse, LocalDate dateHausse) {}

    /** Obligation à venir, avec un montant estimé d'après les dernières déclarations du même impôt. */
    public record PrevisionDTO(String impot, String periode, Integer annee, LocalDate dateLimite,
                               BigDecimal montantEstime, int nbReferences) {}
}
