package com.dgi.recouvrement.util;

import com.dgi.recouvrement.entity.Notification;

import java.time.LocalDate;

/**
 * Référence et délai d'une mise en demeure.
 * La référence s'appuie sur l'identifiant de la notification (unique, jamais réutilisé) : MED-2026-000062.
 * Les mises en demeure envoyées avant l'ajout de ces colonnes sont relues avec les mêmes règles.
 */
public final class MisesEnDemeure {

    public static final String NIVEAU = "MISE_EN_DEMEURE";

    private MisesEnDemeure() {}

    public static String reference(Notification n) {
        if (n.getReferenceMiseEnDemeure() != null) return n.getReferenceMiseEnDemeure();
        int annee = n.getDateEnvoi() != null ? n.getDateEnvoi().getYear() : LocalDate.now().getYear();
        return String.format("MED-%d-%06d", annee, n.getId());
    }

    public static LocalDate dateLimiteRegularisation(Notification n, long delaiJours) {
        if (n.getDateLimiteRegularisation() != null) return n.getDateLimiteRegularisation();
        LocalDate envoi = n.getDateEnvoi() != null ? n.getDateEnvoi().toLocalDate() : LocalDate.now();
        return envoi.plusDays(delaiJours);
    }
}
