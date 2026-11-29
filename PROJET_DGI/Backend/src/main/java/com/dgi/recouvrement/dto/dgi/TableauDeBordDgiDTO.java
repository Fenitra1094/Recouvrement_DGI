package com.dgi.recouvrement.dto.dgi;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Tableau de bord DGI : les indicateurs essentiels du recouvrement.
 * Filtres : centre (ou tous), exercice (année de la date limite ; vide = toutes), impôt (vide = tous).
 * Les restes dus viennent du même calcul que l'espace contribuable (CalculEcheance).
 */
public record TableauDeBordDgiDTO(
        String perimetre,
        LocalDate dateDuJour,
        Integer annee,
        String impot,

        // 1. Stock de créances
        BigDecimal resteARecouvrer,
        BigDecimal dontPenalites,
        int contribuablesDebiteurs,
        int contribuables,

        // 2. Encaissements et taux de recouvrement
        BigDecimal encaisse,
        int tauxRecouvrement,             // encaissé ÷ (encaissé + reste dû), en %

        // 3. Civisme fiscal : obligations échues
        int obligationsEchues,
        int obligationsDeclarees,
        int tauxDeclaration,              // déclarées ÷ échues, en %

        // 4. Où est l'argent dû
        List<ImpotDTO> resteParImpot,
        List<AncienneteDTO> anciennete,

        // Valeurs possibles des filtres
        List<Integer> anneesDisponibles,
        List<String> impotsDisponibles,
        List<CentreDTO> centres,
        String centreAgent
) {
    public record ImpotDTO(String code, BigDecimal montant, int partPct) {}

    /** tranche : MOINS_3_MOIS, DE_3_A_12_MOIS, PLUS_1_AN */
    public record AncienneteDTO(String tranche, String libelle, BigDecimal montant, int nombre, int partPct) {}

    public record CentreDTO(String code, String nom) {}
}
