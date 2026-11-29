package com.dgi.recouvrement.entity;

import jakarta.persistence.*;

/**
 * Type de changement du dossier fiscal (référentiel) : changement de régime, de centre, ajout ou fin d'impôt,
 * cessation, reprise, passages automatiques. "automatique" dit qui le déclenche : le système ou le chef de centre.
 */
@Entity
@Table(name = "types_operation")
public class TypeOperation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_types_operation")
    private Integer id;

    @Column(nullable = false, unique = true, length = 40)
    private String code;

    @Column(nullable = false, length = 100)
    private String libelle;

    @Column(nullable = false)
    private boolean automatique;

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getLibelle() { return libelle; }
    public void setLibelle(String libelle) { this.libelle = libelle; }
    public boolean isAutomatique() { return automatique; }
    public void setAutomatique(boolean automatique) { this.automatique = automatique; }
}
