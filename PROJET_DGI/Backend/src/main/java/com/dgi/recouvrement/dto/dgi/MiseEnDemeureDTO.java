package com.dgi.recouvrement.dto.dgi;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Une mise en demeure (une lettre par contribuable et par campagne) et l'état actuel des obligations qu'elle vise.
 * statut :
 * - EN_DELAI     : le délai de régularisation court encore ;
 * - A_POURSUIVRE : délai dépassé et au moins une obligation non régularisée -> décision de la DGI (ATD...) ;
 * - REGULARISEE  : toutes les obligations visées ont été déclarées / payées.
 */
public record MiseEnDemeureDTO(
        Long idNotification,
        String reference,
        LocalDate dateMiseEnDemeure,
        LocalDate dateLimiteRegularisation,
        long delaiRegularisationJours,
        String statut,
        long joursRestants,
        String nif,
        String raisonSociale,
        String adresse,
        String telephone,
        String email,
        String centreFiscal,
        String adresseCentre,
        BigDecimal montantMisEnDemeure,
        BigDecimal resteActuel,
        int nbObligations,
        int nbRegularisees,
        List<LigneDTO> lignes
) {
    /**
     * situation : NON_DECLAREE, IMPAYEE, CHEQUE_EN_ATTENTE, DECLAREE (déclarée depuis), PAYEE.
     * montantMisEnDemeure : montant à la date de la mise en demeure (vide pour une déclaration manquante).
     */
    public record LigneDTO(String nature, String impot, String impotLibelle, String periode, Integer annee,
                           LocalDate dateLimite, long joursRetard, BigDecimal montantMisEnDemeure,
                           BigDecimal resteActuel, String situation, boolean regularisee) {}
}
