package com.dgi.recouvrement.entity;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "assujettissement")
public class Assujettissement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_assujettissement")
    private Integer idAssujettissement;

    @Column(name = "date_debut", nullable = false)
    private LocalDate dateDebut;

    @Column(name = "date_fin")
    private LocalDate dateFin;

    @Column(name = "est_actif")
    private Boolean estActif = true;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "id_types_impots", nullable = false)
    private TypeImpots typeImpots;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_contribuables", nullable = false)
    private Contribuable contribuable;

    /**
     * La ligne couvre-t-elle une période [debut, fin] ? Même règle que la vue de relance :
     * une ligne close (date_fin) reste active pour les périodes d'avant sa fin, qui restent dues.
     */
    public boolean couvre(LocalDate debutPeriode, LocalDate finPeriode) {
        return Boolean.TRUE.equals(estActif)
                && !dateDebut.isAfter(finPeriode)
                && (dateFin == null || !dateFin.isBefore(debutPeriode));
    }

    /** EN_COURS, A_VENIR (date de début future), TERMINE (date de fin passée) ou ANNULE. */
    public String etat(LocalDate jour) {
        if (!Boolean.TRUE.equals(estActif)) return "ANNULE";
        if (dateDebut.isAfter(jour)) return "A_VENIR";
        if (dateFin != null && dateFin.isBefore(jour)) return "TERMINE";
        return "EN_COURS";
    }

    /** Ouverte = pas encore de date de fin. */
    public boolean estOuverte() {
        return Boolean.TRUE.equals(estActif) && dateFin == null;
    }

    // Getters & Setters
    public Integer getIdAssujettissement() { return idAssujettissement; }
    public void setIdAssujettissement(Integer id) { this.idAssujettissement = id; }

    public LocalDate getDateDebut() { return dateDebut; }
    public void setDateDebut(LocalDate dateDebut) { this.dateDebut = dateDebut; }

    public LocalDate getDateFin() { return dateFin; }
    public void setDateFin(LocalDate dateFin) { this.dateFin = dateFin; }

    public Boolean getEstActif() { return estActif; }
    public void setEstActif(Boolean estActif) { this.estActif = estActif; }

    public TypeImpots getTypeImpots() { return typeImpots; }
    public void setTypeImpots(TypeImpots typeImpots) { this.typeImpots = typeImpots; }

    public Contribuable getContribuable() { return contribuable; }
    public void setContribuable(Contribuable contribuable) { this.contribuable = contribuable; }
}