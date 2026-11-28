package com.dgi.recouvrement.service.contribuable;

import com.dgi.recouvrement.config.BordereauProperties;
import com.dgi.recouvrement.config.PenaliteProperties;
import com.dgi.recouvrement.config.RelanceProperties;
import com.dgi.recouvrement.dto.contribuable.AideParametresDTO;
import com.dgi.recouvrement.dto.contribuable.ChangementMotDePasseRequest;
import com.dgi.recouvrement.dto.contribuable.ProfilDTO;
import com.dgi.recouvrement.dto.contribuable.ProfilDTO.AssujettissementDTO;
import com.dgi.recouvrement.dto.contribuable.ProfilDTO.CentreDTO;
import com.dgi.recouvrement.entity.CentreFiscal;
import com.dgi.recouvrement.entity.Contribuable;
import com.dgi.recouvrement.entity.TypeImpots;
import com.dgi.recouvrement.exception.RegleMetierException;
import com.dgi.recouvrement.repository.AssujettissementRepository;
import com.dgi.recouvrement.repository.ContribuableRepository;
import com.dgi.recouvrement.repository.TypeImpotsRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

/**
 * Profil du contribuable et paramètres de la page Aide.
 * Les coordonnées ne sont PAS modifiables ici : un changement d'adresse, de téléphone ou d'email
 * se déclare au centre fiscal avec un justificatif (sinon un contribuable pourrait se rendre injoignable).
 * Seul le mot de passe, qui ne touche à aucune donnée fiscale, peut être changé en ligne.
 */
@Service
public class ProfilService {

    private static final int LONGUEUR_MIN_MOT_DE_PASSE = 8;
    private static final String[] NOMS_MOIS = {"janvier", "février", "mars", "avril", "mai", "juin", "juillet",
            "août", "septembre", "octobre", "novembre", "décembre"};

    private final ContribuableRepository contribuableRepository;
    private final AssujettissementRepository assujettissementRepository;
    private final TypeImpotsRepository typeImpotsRepository;
    private final PasswordEncoder passwordEncoder;
    private final PenaliteProperties penalites;
    private final BordereauProperties bordereau;
    private final RelanceProperties relance;

    public ProfilService(ContribuableRepository contribuableRepository,
                         AssujettissementRepository assujettissementRepository,
                         TypeImpotsRepository typeImpotsRepository,
                         PasswordEncoder passwordEncoder,
                         PenaliteProperties penalites,
                         BordereauProperties bordereau,
                         RelanceProperties relance) {
        this.contribuableRepository = contribuableRepository;
        this.assujettissementRepository = assujettissementRepository;
        this.typeImpotsRepository = typeImpotsRepository;
        this.passwordEncoder = passwordEncoder;
        this.penalites = penalites;
        this.bordereau = bordereau;
        this.relance = relance;
    }

    @Transactional(readOnly = true)
    public ProfilDTO getProfil(String nif) {
        Contribuable c = trouver(nif);

        CentreFiscal cf = c.getCentreFiscal();
        CentreDTO centre = cf == null ? null : new CentreDTO(cf.getCode(), cf.getNom(),
                cf.getTypeCentre() != null ? cf.getTypeCentre().getLibelle() : null, cf.getRegion(), cf.getAdresse());

        java.time.LocalDate aujourdHui = java.time.LocalDate.now();
        List<String> ordre = List.of("EN_COURS", "A_VENIR", "TERMINE");
        List<AssujettissementDTO> assujettissements = assujettissementRepository.findByContribuable(c).stream()
                .filter(a -> a.getTypeImpots() != null && !"ANNULE".equals(a.etat(aujourdHui)))
                .sorted(Comparator.comparing((com.dgi.recouvrement.entity.Assujettissement a) -> ordre.indexOf(a.etat(aujourdHui)))
                        .thenComparing(a -> a.getTypeImpots().getCode())
                        .thenComparing(com.dgi.recouvrement.entity.Assujettissement::getDateDebut))
                .map(a -> new AssujettissementDTO(a.getTypeImpots().getCode(), a.getTypeImpots().getLibelle(),
                        a.getTypeImpots().getPeriodicite(), a.getDateDebut(), a.getDateFin(),
                        "EN_COURS".equals(a.etat(aujourdHui)), echeance(a.getTypeImpots()), a.etat(aujourdHui)))
                .toList();

        return new ProfilDTO(c.getNif(), c.getRaisonSociale(),
                c.getStatutContribuable() != null ? c.getStatutContribuable().getCode() : null,
                c.getStatutContribuable() != null ? c.getStatutContribuable().getLibelle() : null,
                c.getRegimeFiscal() != null ? c.getRegimeFiscal().getCode() : null,
                c.getRegimeFiscal() != null ? c.getRegimeFiscal().getLibelle() : null,
                c.getRegimeFiscal() != null ? c.getRegimeFiscal().getDescription() : null,
                c.getChiffreAffairesAnnuel(), c.getEmail(), c.getTelephone(), c.getAdresse(),
                centre, assujettissements);
    }

    @Transactional
    public void changerMotDePasse(String nif, ChangementMotDePasseRequest req) {
        if (req == null || req.ancien() == null || req.ancien().isEmpty()) {
            throw new RegleMetierException("Saisissez votre mot de passe actuel.");
        }
        String nouveau = req.nouveau() == null ? "" : req.nouveau();
        if (nouveau.length() < LONGUEUR_MIN_MOT_DE_PASSE) {
            throw new RegleMetierException("Le nouveau mot de passe doit contenir au moins "
                    + LONGUEUR_MIN_MOT_DE_PASSE + " caractères.");
        }
        if (!nouveau.matches(".*[A-Za-z].*") || !nouveau.matches(".*\\d.*")) {
            throw new RegleMetierException("Le nouveau mot de passe doit contenir au moins une lettre et un chiffre.");
        }
        Contribuable c = trouver(nif);
        if (!passwordEncoder.matches(req.ancien(), c.getMotDePasse())) {
            throw new RegleMetierException("Le mot de passe actuel est incorrect.");
        }
        if (passwordEncoder.matches(nouveau, c.getMotDePasse())) {
            throw new RegleMetierException("Le nouveau mot de passe doit être différent de l'actuel.");
        }
        c.setMotDePasse(passwordEncoder.encode(nouveau));
        contribuableRepository.save(c);
    }

    public AideParametresDTO getParametresAide() {
        List<AideParametresDTO.ImpotDTO> impots = typeImpotsRepository.findAll().stream()
                .sorted(Comparator.comparing(TypeImpots::getIdTypesImpots))
                .map(t -> new AideParametresDTO.ImpotDTO(t.getCode(), t.getLibelle(), t.getPeriodicite(), echeance(t)))
                .toList();
        return new AideParametresDTO(penalites.getTauxMensuel(), penalites.isMoisEntames(),
                bordereau.getValiditeJours(), relance.getMiseEnDemeureApres(), impots);
    }

    /** Date limite en clair, d'après les colonnes echeance_* de types_impots. */
    static String echeance(TypeImpots t) {
        Integer jour = t.getEcheanceJour();
        if (jour == null) return null;
        if ("MENSUELLE".equalsIgnoreCase(t.getPeriodicite())) {
            Integer decalage = t.getEcheanceDecalageMois();
            if (decalage == null || decalage == 1) return "le " + jour + " du mois suivant la période";
            return "le " + jour + ", " + decalage + " mois après la période";
        }
        Integer mois = t.getEcheanceMois();
        if (mois == null || mois < 1 || mois > 12) return null;
        return "le " + jour + " " + NOMS_MOIS[mois - 1] + " de l'année suivant l'exercice";
    }

    private Contribuable trouver(String nif) {
        return contribuableRepository.findByNif(nif)
                .orElseThrow(() -> new RegleMetierException("Contribuable introuvable pour le NIF " + nif + "."));
    }
}
