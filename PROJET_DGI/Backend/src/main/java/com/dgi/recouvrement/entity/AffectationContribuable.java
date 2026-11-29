package com.dgi.recouvrement.entity;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Journal des changements du dossier fiscal d'un contribuable (MCD : affectations_contribuables).
 * Chaque changement de régime, entrée ou sortie d'un impôt, cessation ou reprise d'activité y est inscrit,
 * avec son auteur : le chef de centre qui l'a enregistré, ou le système pour un passage automatique.
 * Une ligne n'est jamais modifiée ni supprimée : c'est la trace de qui a fait quoi, quand et pourquoi.
 */
@Entity
@Table(name = "affectations_contribuables")
public class AffectationContribuable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_affectations_contribuables")
    private Long id;

    /** Type de changement ; son champ "automatique" dit s'il vient du système ou du chef de centre. */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "id_types_operation", nullable = false)
    private TypeOperation typeOperation;

    @Column(name = "date_changement", nullable = false)
    private LocalDateTime dateChangement = LocalDateTime.now();

    /** Date à partir de laquelle le changement s'applique aux obligations fiscales. */
    @Column(name = "date_effet", nullable = false)
    private LocalDate dateEffet;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "ancien_regime")
    private RegimeFiscal ancienRegime;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "nouveau_regime")
    private RegimeFiscal nouveauRegime;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "ancien_centre_fiscal")
    private CentreFiscal ancienCentre;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "nouveau_centre_fiscal")
    private CentreFiscal nouveauCentre;

    /** Impôt ajouté ou retiré (AJOUT_IMPOT, FIN_IMPOT). */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "id_types_impots")
    private TypeImpots typeImpots;

    @Column(name = "motif", length = 500, nullable = false)
    private String motif;

    /**
     * N° du dossier papier archivé au centre : les pièces apportées par le contribuable, examinées et signées.
     * Vide pour un changement automatique (sa justification est la déclaration elle-même).
     */
    @Column(name = "reference_dossier", length = 100)
    private String referenceDossier;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "id_contribuables", nullable = false)
    private Contribuable contribuable;

    /** Chef de centre auteur du changement ; vide pour un changement automatique. */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "id_agents_dgi")
    private AgentDgi agent;

    public AffectationContribuable() {}

    public Long getId() { return id; }
    public TypeOperation getTypeOperation() { return typeOperation; }
    public void setTypeOperation(TypeOperation typeOperation) { this.typeOperation = typeOperation; }
    public LocalDateTime getDateChangement() { return dateChangement; }
    public void setDateChangement(LocalDateTime dateChangement) { this.dateChangement = dateChangement; }
    public LocalDate getDateEffet() { return dateEffet; }
    public void setDateEffet(LocalDate dateEffet) { this.dateEffet = dateEffet; }
    public RegimeFiscal getAncienRegime() { return ancienRegime; }
    public void setAncienRegime(RegimeFiscal ancienRegime) { this.ancienRegime = ancienRegime; }
    public RegimeFiscal getNouveauRegime() { return nouveauRegime; }
    public void setNouveauRegime(RegimeFiscal nouveauRegime) { this.nouveauRegime = nouveauRegime; }
    public CentreFiscal getAncienCentre() { return ancienCentre; }
    public void setAncienCentre(CentreFiscal ancienCentre) { this.ancienCentre = ancienCentre; }
    public CentreFiscal getNouveauCentre() { return nouveauCentre; }
    public void setNouveauCentre(CentreFiscal nouveauCentre) { this.nouveauCentre = nouveauCentre; }
    public TypeImpots getTypeImpots() { return typeImpots; }
    public void setTypeImpots(TypeImpots typeImpots) { this.typeImpots = typeImpots; }
    public String getMotif() { return motif; }
    public void setMotif(String motif) { this.motif = motif; }
    public String getReferenceDossier() { return referenceDossier; }
    public void setReferenceDossier(String referenceDossier) { this.referenceDossier = referenceDossier; }
    public Contribuable getContribuable() { return contribuable; }
    public void setContribuable(Contribuable contribuable) { this.contribuable = contribuable; }
    public AgentDgi getAgent() { return agent; }
    public void setAgent(AgentDgi agent) { this.agent = agent; }
}
