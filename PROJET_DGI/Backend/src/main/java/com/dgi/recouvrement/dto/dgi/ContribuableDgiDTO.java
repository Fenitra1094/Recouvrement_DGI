package com.dgi.recouvrement.dto.dgi;

import com.dgi.recouvrement.dto.NotificationDTO;
import com.dgi.recouvrement.dto.contribuable.DashboardSummaryDTO.EcheanceDTO;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Contribuables vus par la DGI : une ligne de la liste, et la fiche complète. */
public final class ContribuableDgiDTO {

    private ContribuableDgiDTO() {}

    /** situation : A_JOUR, ECHEANCE_PROCHE, EN_RETARD, NON_DECLAREE (même calcul que l'espace contribuable) */
    public record LigneDTO(String nif, String raisonSociale, String centreCode, String centreNom,
                           String regimeCode, String statutCode, String statutLibelle, String situation,
                           BigDecimal resteAPayer, int nbEnRetard, int nbNonDeclarees, long joursRetardMax,
                           String telephone, String email) {}

    public record FicheDTO(LigneDTO identite, String adresse, BigDecimal chiffreAffairesAnnuel,
                           String regimeLibelle, BigDecimal soldePrincipal, BigDecimal soldePenalites,
                           BigDecimal totalPaye, List<EcheanceDTO> obligations, List<PaiementDTO> paiements,
                           List<NotificationDTO> relances, DossierFiscalDTO dossier) {}

    /** statut : VALIDE, EN_ATTENTE, REJETE */
    public record PaiementDTO(LocalDate date, String reference, String referenceBv, String mode, String impot,
                              String periode, Integer annee, BigDecimal montant, String statut, String agent) {}
}
