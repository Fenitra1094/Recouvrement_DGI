package com.dgi.recouvrement.service.dgi;

import com.dgi.recouvrement.config.RelanceProperties;
import com.dgi.recouvrement.dto.contribuable.DashboardSummaryDTO.EcheanceDTO;
import com.dgi.recouvrement.dto.dgi.MiseEnDemeureDTO;
import com.dgi.recouvrement.dto.dgi.MiseEnDemeureDTO.LigneDTO;
import com.dgi.recouvrement.entity.Contribuable;
import com.dgi.recouvrement.entity.Notification;
import com.dgi.recouvrement.entity.Relance;
import com.dgi.recouvrement.repository.DeclarationRepository;
import com.dgi.recouvrement.repository.RelanceRepository;
import com.dgi.recouvrement.service.contribuable.CalculEcheance;
import com.dgi.recouvrement.util.MisesEnDemeure;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Suivi des mises en demeure côté DGI.
 * La mise en demeure est le dernier envoi automatique ; une fois son délai passé sans régularisation,
 * c'est au chef de centre de décider de la suite (ATD...). Cet écran lui donne la liste des dossiers concernés.
 */
@Service
public class MiseEnDemeureService {

    private final RelanceRepository relanceRepository;
    private final DeclarationRepository declarationRepository;
    private final CalculEcheance calculEcheance;
    private final ModeleEmailRelance modele;
    private final RelanceProperties props;

    public MiseEnDemeureService(RelanceRepository relanceRepository, DeclarationRepository declarationRepository,
                                CalculEcheance calculEcheance, ModeleEmailRelance modele, RelanceProperties props) {
        this.relanceRepository = relanceRepository;
        this.declarationRepository = declarationRepository;
        this.calculEcheance = calculEcheance;
        this.modele = modele;
        this.props = props;
    }

    @Transactional(readOnly = true)
    public List<MiseEnDemeureDTO> lister() {
        LocalDate aujourdHui = LocalDate.now();

        // Dernière mise en demeure de chaque obligation (une obligation = contribuable, impôt, période, nature)
        Map<String, Relance> derniereParObligation = new LinkedHashMap<>();
        for (Relance r : relanceRepository.findByTypeRelanceCodeOrderByDateRelanceDesc(MisesEnDemeure.NIVEAU)) {
            if (!com.dgi.recouvrement.securite.SessionCourante.dansMonCentre(r.getContribuable())) continue; // centre de l'agent connecté
            derniereParObligation.putIfAbsent(cle(r), r);
        }

        // Regroupées par lettre (notification), la plus récente d'abord
        Map<Long, List<Relance>> parLettre = new LinkedHashMap<>();
        derniereParObligation.values().forEach(r ->
                parLettre.computeIfAbsent(r.getNotification().getId(), k -> new ArrayList<>()).add(r));

        List<MiseEnDemeureDTO> dossiers = new ArrayList<>();
        for (List<Relance> relances : parLettre.values()) {
            Notification n = relances.get(0).getNotification();
            Contribuable c = n.getContribuable();
            LocalDate dateLimite = MisesEnDemeure.dateLimiteRegularisation(n, props.getDelaiRegularisationJours());

            List<LigneDTO> lignes = relances.stream()
                    .map(r -> ligne(r, aujourdHui))
                    .sorted(Comparator.comparing(LigneDTO::dateLimite, Comparator.nullsLast(Comparator.naturalOrder())))
                    .toList();
            int regularisees = (int) lignes.stream().filter(LigneDTO::regularisee).count();
            BigDecimal montantMed = lignes.stream().map(LigneDTO::montantMisEnDemeure).filter(Objects::nonNull)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal reste = lignes.stream().filter(l -> !l.regularisee()).map(LigneDTO::resteActuel)
                    .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);

            String statut = regularisees == lignes.size() ? "REGULARISEE"
                    : aujourdHui.isAfter(dateLimite) ? "A_POURSUIVRE" : "EN_DELAI";

            dossiers.add(new MiseEnDemeureDTO(n.getId(), MisesEnDemeure.reference(n),
                    n.getDateEnvoi() != null ? n.getDateEnvoi().toLocalDate() : null, dateLimite,
                    props.getDelaiRegularisationJours(), statut, ChronoUnit.DAYS.between(aujourdHui, dateLimite),
                    c.getNif(), c.getRaisonSociale(), c.getAdresse(), c.getTelephone(), c.getEmail(),
                    c.getCentreFiscal() != null ? c.getCentreFiscal().getNom() : null,
                    c.getCentreFiscal() != null ? c.getCentreFiscal().getAdresse() : null,
                    montantMed, reste, lignes.size(), regularisees, lignes));
        }
        return dossiers;
    }

    /** Situation actuelle d'une obligation mise en demeure. */
    private LigneDTO ligne(Relance r, LocalDate aujourdHui) {
        String impot = r.getTypeImpots() != null ? r.getTypeImpots().getCode() : "IMPOT";
        String libelle = r.getTypeImpots() != null ? r.getTypeImpots().getLibelle() : "";
        LocalDate dateLimite = modele.dateLimite(r);

        if (r.estNonDeclaree()) {
            boolean deposee = declarationRepository.existsByContribuableIdContribuablesAndTypeImpotsCodeAndPeriodeAndAnnee(
                    r.getContribuable().getIdContribuables(), impot, r.getPeriode(), r.getAnnee());
            return new LigneDTO(r.getNature(), impot, libelle, r.getPeriode(), r.getAnnee(), dateLimite,
                    r.getJoursRetard(), null, null, deposee ? "DECLAREE" : "NON_DECLAREE", deposee);
        }

        EcheanceDTO e = calculEcheance.calculer(r.getDette().getDeclaration(), r.getDette(), aujourdHui);
        String situation = switch (e.getStatut()) {
            case "PAYEE" -> "PAYEE";
            case "EN_ATTENTE_ENCAISSEMENT" -> "CHEQUE_EN_ATTENTE";
            default -> "IMPAYEE";
        };
        boolean regularisee = "PAYEE".equals(situation);
        return new LigneDTO(r.getNature(), impot, libelle, r.getPeriode(), r.getAnnee(), dateLimite,
                r.getJoursRetard(), r.getMontantDu(), regularisee ? BigDecimal.ZERO : e.getResteAPayer(),
                situation, regularisee);
    }

    private static String cle(Relance r) {
        return r.getContribuable().getIdContribuables() + "|"
                + (r.getTypeImpots() != null ? r.getTypeImpots().getIdTypesImpots() : "") + "|"
                + r.getPeriode() + "|" + r.getAnnee() + "|" + r.getNature();
    }
}
