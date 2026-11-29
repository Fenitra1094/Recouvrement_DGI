package com.dgi.recouvrement.dto.dgi;

import java.time.LocalDate;

/**
 * Changement enregistré par le chef de centre après examen des pièces, en face à face avec le contribuable.
 * @param matriculeAgent chef de centre auteur (le changement reste tracé à son nom)
 * @param regime         changement de régime / reprise : IS ou IR
 * @param codeImpot      ajout ou fin d'un impôt hors régime (IRSA)
 * @param dateEffet      date d'effet (1er janvier pour un changement de régime)
 * @param motif          raison du changement (obligatoire)
 * @param referenceDossier n° du dossier papier où sont archivées les pièces signées (obligatoire)
 * @param codeCentre     transfert vers un autre centre fiscal
 */
public record OperationDossierRequest(String matriculeAgent, String regime, String codeImpot, LocalDate dateEffet,
                                      String motif, String referenceDossier, String codeCentre) {}
