package com.dgi.recouvrement.dto.contribuable;

import java.math.BigDecimal;
import java.util.List;

/**
 * Valeurs affichées dans la page Aide, lues dans la configuration (config/*.properties et types_impots) :
 * si la DGI change un taux ou une date limite, l'aide suit sans modifier l'écran.
 */
public record AideParametresDTO(
        BigDecimal tauxPenaliteMensuel,
        boolean moisEntames,
        int validiteBordereauJours,
        long miseEnDemeureApres,
        List<ImpotDTO> impots
) {
    public record ImpotDTO(String code, String libelle, String periodicite, String echeance) {}
}
