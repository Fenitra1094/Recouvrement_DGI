package com.dgi.recouvrement.service.dgi;

import com.dgi.recouvrement.dto.dgi.DossierFiscalDTO;
import com.dgi.recouvrement.dto.dgi.DossierFiscalDTO.AssujettissementDTO;
import com.dgi.recouvrement.dto.dgi.DossierFiscalDTO.MouvementDTO;
import com.dgi.recouvrement.dto.dgi.OperationDossierRequest;
import com.dgi.recouvrement.entity.*;
import com.dgi.recouvrement.exception.RegleMetierException;
import com.dgi.recouvrement.repository.*;
import com.dgi.recouvrement.service.declaration.CalculImpot;
import com.dgi.recouvrement.service.declaration.RattachementCentre;
import com.dgi.recouvrement.util.LibellesFiscaux;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Régime fiscal et assujettissements d'un contribuable.
 *
 * Deux façons de changer un dossier, jamais de demande en ligne :
 * - AUTOMATIQUE : passage de l'IS au régime du réel quand le CA déclaré dépasse le seuil (règle sans exception) ;
 * - CHEF DE CENTRE : baisse de régime, ajout ou fin d'un impôt, cessation, reprise. Le contribuable vient au
 *   centre avec ses pièces ; le chef les examine et enregistre lui-même le changement, qui reste tracé à son nom.
 *
 * Garde-fous : seul un chef de centre, et seulement pour un contribuable de son centre ; motif et pièces
 * obligatoires ; une date de fin n'efface jamais les périodes antérieures, qui restent dues et relancées
 * (la ligne d'assujettissement reste active avec une date_fin, comme le lit la vue de relance).
 */
@Service
public class DossierFiscalService {

    /** Impôts qui dépendent du régime : ils changent avec lui, jamais un par un. */
    private static final Set<String> IMPOTS_DU_REGIME = Set.of("IS", "IR", "TVA");

    private final ContribuableRepository contribuableRepository;
    private final AssujettissementRepository assujettissementRepository;
    private final AffectationContribuableRepository affectationRepository;
    private final AgentDgiRepository agentDgiRepository;
    private final RegimeFiscalRepository regimeFiscalRepository;
    private final StatutContribuableRepository statutRepository;
    private final TypeImpotsRepository typeImpotsRepository;
    private final DeclarationRepository declarationRepository;
    private final NotificationRepository notificationRepository;
    private final TypeNotificationRepository typeNotificationRepository;
    private final CalculImpot calculImpot;
    private final RattachementCentre rattachementCentre;
    private final CentreFiscalRepository centreFiscalRepository;
    private final TypeOperationRepository typeOperationRepository;

    public DossierFiscalService(ContribuableRepository contribuableRepository,
                                AssujettissementRepository assujettissementRepository,
                                AffectationContribuableRepository affectationRepository,
                                AgentDgiRepository agentDgiRepository,
                                RegimeFiscalRepository regimeFiscalRepository,
                                StatutContribuableRepository statutRepository,
                                TypeImpotsRepository typeImpotsRepository,
                                DeclarationRepository declarationRepository,
                                NotificationRepository notificationRepository,
                                TypeNotificationRepository typeNotificationRepository,
                                CalculImpot calculImpot,
                                RattachementCentre rattachementCentre,
                                CentreFiscalRepository centreFiscalRepository,
                                TypeOperationRepository typeOperationRepository) {
        this.typeOperationRepository = typeOperationRepository;
        this.rattachementCentre = rattachementCentre;
        this.centreFiscalRepository = centreFiscalRepository;
        this.contribuableRepository = contribuableRepository;
        this.assujettissementRepository = assujettissementRepository;
        this.affectationRepository = affectationRepository;
        this.agentDgiRepository = agentDgiRepository;
        this.regimeFiscalRepository = regimeFiscalRepository;
        this.statutRepository = statutRepository;
        this.typeImpotsRepository = typeImpotsRepository;
        this.declarationRepository = declarationRepository;
        this.notificationRepository = notificationRepository;
        this.typeNotificationRepository = typeNotificationRepository;
        this.calculImpot = calculImpot;
    }

    // ===================== Lecture =====================

    @Transactional(readOnly = true)
    public DossierFiscalDTO dossier(String nif) {
        Contribuable c = contribuable(nif);
        LocalDate aujourdHui = LocalDate.now();
        List<AssujettissementDTO> assujettissements = assujettissementRepository.findByContribuable(c).stream()
                .filter(a -> a.getTypeImpots() != null)
                .sorted(Comparator.comparing((Assujettissement a) -> a.getTypeImpots().getCode())
                        .thenComparing(Assujettissement::getDateDebut))
                .map(a -> new AssujettissementDTO(a.getIdAssujettissement(), a.getTypeImpots().getCode(),
                        a.getTypeImpots().getLibelle(), a.getTypeImpots().getPeriodicite(), a.getDateDebut(),
                        a.getDateFin(), a.etat(aujourdHui), IMPOTS_DU_REGIME.contains(a.getTypeImpots().getCode())))
                .toList();
        return new DossierFiscalDTO(c.getNif(), c.getRaisonSociale(),
                c.getStatutContribuable() != null ? c.getStatutContribuable().getCode() : null,
                c.getStatutContribuable() != null ? c.getStatutContribuable().getLibelle() : null,
                c.getRegimeFiscal() != null ? c.getRegimeFiscal().getCode() : null,
                c.getRegimeFiscal() != null ? c.getRegimeFiscal().getLibelle() : null,
                c.getCentreFiscal() != null ? c.getCentreFiscal().getCode() : null,
                c.getCentreFiscal() != null ? c.getCentreFiscal().getNom() : null,
                c.getChiffreAffairesAnnuel(), calculImpot.seuilChiffreAffaires(),
                RattachementCentre.niveau(c.getCentreFiscal()), rattachementCentre.niveauPourCa(c.getChiffreAffairesAnnuel()),
                rattachementCentre.seuilSre(), rattachementCentre.seuilDge(),
                centreFiscalRepository.findAll().stream()
                        .filter(cf -> !Boolean.FALSE.equals(cf.getEstActif()))
                        .sorted(Comparator.comparing(cf -> RattachementCentre.rang(RattachementCentre.niveau(cf))))
                        .map(cf -> new DossierFiscalDTO.CentreDTO(cf.getCode(), cf.getNom(), RattachementCentre.niveau(cf), cf.getRegion()))
                        .toList(),
                assujettissements,
                affectationRepository.findByContribuableNifOrderByDateChangementDesc(nif).stream().map(this::versDto).toList());
    }

    @Transactional(readOnly = true)
    public List<MouvementDTO> journal() {
        return affectationRepository.findTop200ByOrderByDateChangementDesc().stream()
                .filter(a -> com.dgi.recouvrement.securite.SessionCourante.dansMonCentre(a.getContribuable())).map(this::versDto).toList();
    }

    // ===================== Changements par le chef de centre =====================

    /** Changement de régime (baisse IR -> IS, ou passage volontaire), au 1er janvier d'un exercice. */
    @Transactional
    public DossierFiscalDTO changerRegime(String nif, OperationDossierRequest r) {
        Contribuable c = contribuable(nif);
        AgentDgi chef = chefDuCentre(r, c);
        RegimeFiscal nouveau = regime(r.regime());
        RegimeFiscal ancien = c.getRegimeFiscal();
        if (estCesse(c)) throw new RegleMetierException("Ce contribuable a cessé son activité : enregistrez une reprise d'activité.");
        if (ancien != null && ancien.getCode().equals(nouveau.getCode())) {
            throw new RegleMetierException("Le contribuable est déjà au régime " + nouveau.getLibelle() + ".");
        }
        LocalDate effet = obligatoire(r.dateEffet(), "la date d'effet");
        if (effet.getDayOfMonth() != 1 || effet.getMonthValue() != 1) {
            throw new RegleMetierException("Un changement de régime prend effet au 1er janvier d'un exercice.");
        }
        basculerRegime(c, nouveau, effet);
        tracer(c, "CHANGEMENT_REGIME", chef, effet, ancien, nouveau, null,
                motif(r), referenceDossier(r));
        notifier(c, "Changement de régime fiscal",
                "Votre centre fiscal a enregistré votre passage du régime " + libelle(ancien) + " au régime "
                        + nouveau.getLibelle() + " à compter du " + LibellesFiscaux.date(effet) + ". Vos impôts à déclarer "
                        + "sont désormais : " + String.join(", ", CalculImpot.impotsDuRegime(nouveau.getCode()))
                        + ". Les périodes antérieures restent dues selon l'ancien régime.");
        return dossier(nif);
    }

    /** Ajout d'un impôt hors régime (IRSA : le contribuable embauche des salariés). */
    @Transactional
    public DossierFiscalDTO ajouterImpot(String nif, OperationDossierRequest r) {
        Contribuable c = contribuable(nif);
        AgentDgi chef = chefDuCentre(r, c);
        TypeImpots type = impotHorsRegime(r.codeImpot());
        if (estCesse(c)) throw new RegleMetierException("Ce contribuable a cessé son activité.");
        LocalDate debut = obligatoire(r.dateEffet(), "la date de début");
        boolean dejaCouvert = assujettissementRepository.findByContribuable(c).stream()
                .anyMatch(a -> a.getTypeImpots().getCode().equals(type.getCode()) && Boolean.TRUE.equals(a.getEstActif())
                        && (a.getDateFin() == null || !a.getDateFin().isBefore(debut)));
        if (dejaCouvert) throw new RegleMetierException("Le contribuable est déjà assujetti à l'impôt " + type.getCode() + " à cette date.");
        ouvrir(c, type, debut);
        tracer(c, "AJOUT_IMPOT", chef, debut, null, null, type, motif(r), referenceDossier(r));
        notifier(c, "Nouvel impôt à déclarer : " + type.getCode(),
                "Votre centre fiscal a enregistré votre assujettissement à l'impôt " + type.getLibelle() + " ("
                        + type.getCode() + ") à compter du " + LibellesFiscaux.date(debut) + ".");
        return dossier(nif);
    }

    /** Fin d'un impôt hors régime (le contribuable n'a plus de salariés). */
    @Transactional
    public DossierFiscalDTO terminerImpot(String nif, OperationDossierRequest r) {
        Contribuable c = contribuable(nif);
        AgentDgi chef = chefDuCentre(r, c);
        TypeImpots type = impotHorsRegime(r.codeImpot());
        LocalDate fin = obligatoire(r.dateEffet(), "la date de fin");
        Assujettissement a = assujettissementRepository.findByContribuable(c).stream()
                .filter(x -> x.getTypeImpots().getCode().equals(type.getCode()) && x.estOuverte())
                .findFirst()
                .orElseThrow(() -> new RegleMetierException("Aucun assujettissement en cours à l'impôt " + type.getCode() + "."));
        fermer(a, fin);
        tracer(c, "FIN_IMPOT", chef, fin, null, null, type, motif(r), referenceDossier(r));
        notifier(c, "Fin de l'impôt " + type.getCode(),
                "Votre centre fiscal a enregistré la fin de votre assujettissement à l'impôt " + type.getLibelle()
                        + " au " + LibellesFiscaux.date(fin) + ". Les périodes jusqu'à cette date restent à déclarer et à payer.");
        return dossier(nif);
    }

    /** Cessation d'activité : plus aucune obligation après la date, mais rien n'est effacé avant. */
    @Transactional
    public DossierFiscalDTO cesserActivite(String nif, OperationDossierRequest r) {
        Contribuable c = contribuable(nif);
        AgentDgi chef = chefDuCentre(r, c);
        if (estCesse(c)) throw new RegleMetierException("La cessation de ce contribuable est déjà enregistrée.");
        LocalDate cessation = obligatoire(r.dateEffet(), "la date de cessation");
        if (cessation.isAfter(LocalDate.now())) {
            throw new RegleMetierException("La date de cessation ne peut pas être dans le futur.");
        }
        for (Assujettissement a : assujettissementRepository.findByContribuable(c)) {
            if (!Boolean.TRUE.equals(a.getEstActif())) continue;
            fermer(a, cessation);
        }
        c.setStatutContribuable(statut("CESSATION"));
        contribuableRepository.save(c);
        tracer(c, "CESSATION", chef, cessation, c.getRegimeFiscal(), null, null,
                motif(r), referenceDossier(r));
        notifier(c, "Cessation d'activité enregistrée",
                "Votre centre fiscal a enregistré la cessation de votre activité au " + LibellesFiscaux.date(cessation)
                        + ". Aucune nouvelle obligation ne sera attendue après cette date. Les déclarations et paiements "
                        + "des périodes antérieures restent dus.");
        return dossier(nif);
    }

    /** Reprise d'activité après une cessation, dans le régime choisi. */
    @Transactional
    public DossierFiscalDTO reprendreActivite(String nif, OperationDossierRequest r) {
        Contribuable c = contribuable(nif);
        AgentDgi chef = chefDuCentre(r, c);
        if (!estCesse(c)) throw new RegleMetierException("Ce contribuable n'est pas en cessation d'activité.");
        RegimeFiscal regime = regime(r.regime());
        LocalDate reprise = obligatoire(r.dateEffet(), "la date de reprise");
        for (String code : CalculImpot.impotsDuRegime(regime.getCode())) ouvrir(c, typeImpot(code), reprise);
        RegimeFiscal ancien = c.getRegimeFiscal();
        c.setRegimeFiscal(regime);
        c.setStatutContribuable(statut("ACTIF"));
        contribuableRepository.save(c);
        tracer(c, "REPRISE_ACTIVITE", chef, reprise, ancien, regime, null,
                motif(r), referenceDossier(r));
        notifier(c, "Reprise d'activité enregistrée",
                "Votre centre fiscal a enregistré la reprise de votre activité au " + LibellesFiscaux.date(reprise)
                        + ", au régime " + regime.getLibelle() + ". Impôts à déclarer : "
                        + String.join(", ", CalculImpot.impotsDuRegime(regime.getCode())) + ".");
        return dossier(nif);
    }

    // ===================== Passage automatique IS -> régime du réel =====================

    /**
     * Appelé à chaque déclaration d'IS : si le CA déclaré dépasse le seuil, le contribuable passe au régime du réel
     * (IR + TVA) au 1er janvier qui suit l'exercice. Aucune intervention humaine : la règle s'applique toujours.
     */
    @Transactional
    public void verifierPassageAutomatique(Contribuable c, int exercice, BigDecimal chiffreAffaires) {
        if (chiffreAffaires == null || chiffreAffaires.compareTo(calculImpot.seuilChiffreAffaires()) <= 0) return;
        if (c.getRegimeFiscal() == null || !"IS".equals(c.getRegimeFiscal().getCode()) || estCesse(c)) return;

        LocalDate effet = LocalDate.of(exercice + 1, 1, 1);
        Assujettissement is = assujettissementRepository.findByContribuable(c).stream()
                .filter(a -> "IS".equals(a.getTypeImpots().getCode()) && a.estOuverte())
                .findFirst().orElse(null);
        if (is == null || is.getDateDebut().isAfter(effet.minusDays(1))) return;
        // Un IS déjà déclaré pour un exercice suivant reste valable : le passage se fait après lui
        int dernierIsDeclare = declarationRepository.findByContribuableNif(c.getNif()).stream()
                .filter(d -> d.getTypeImpots() != null && "IS".equals(d.getTypeImpots().getCode()) && d.getAnnee() != null)
                .mapToInt(com.dgi.recouvrement.entity.Declaration::getAnnee).max().orElse(exercice);
        if (dernierIsDeclare > exercice) effet = LocalDate.of(dernierIsDeclare + 1, 1, 1);

        RegimeFiscal ancien = c.getRegimeFiscal();
        RegimeFiscal reel = regime("IR");
        basculerRegime(c, reel, effet);
        String motif = "CA " + exercice + " déclaré : " + LibellesFiscaux.montant(chiffreAffaires)
                + ", au-dessus du seuil de " + LibellesFiscaux.montant(calculImpot.seuilChiffreAffaires());
        tracer(c, "PASSAGE_AUTOMATIQUE_IS_IR", null, effet, ancien, reel, null,
                motif, null);
        notifier(c, "Changement de régime : passage au régime du réel",
                "Votre chiffre d'affaires " + exercice + " déclaré (" + LibellesFiscaux.montant(chiffreAffaires)
                        + ") dépasse le seuil de l'Impôt Synthétique (" + LibellesFiscaux.montant(calculImpot.seuilChiffreAffaires())
                        + "). Vous passez au régime du réel à compter du " + LibellesFiscaux.date(effet)
                        + " : vous devrez déclarer l'IR (chaque année) et la TVA (chaque mois). "
                        + "Pour toute question, présentez-vous à votre centre fiscal.");
    }

    // ===================== Centre fiscal de rattachement =====================

    /**
     * Passage automatique vers un centre supérieur (CF -> SRE -> DGE) dès que le CA annuel déclaré atteint le seuil.
     * Jamais vers le bas : un retour à un centre inférieur passe par le chef de centre, après examen des pièces.
     */
    @Transactional
    public void verifierCentreAutomatique(Contribuable c, BigDecimal caAnnuel, String origineCa) {
        if (caAnnuel == null || estCesse(c)) return;
        String actuel = RattachementCentre.niveau(c.getCentreFiscal());
        String attendu = rattachementCentre.niveauPourCa(caAnnuel);
        if (RattachementCentre.rang(attendu) <= RattachementCentre.rang(actuel)) return;

        CentreFiscal ancien = c.getCentreFiscal();
        CentreFiscal nouveau = rattachementCentre.centre(attendu, ancien != null ? ancien.getRegion() : null);
        if (nouveau == null) return; // aucun centre de ce niveau : le dossier reste où il est

        c.setCentreFiscal(nouveau);
        contribuableRepository.save(c);
        String motif = origineCa + " : " + LibellesFiscaux.montant(caAnnuel) + ", seuil du " + attendu + " atteint ("
                + LibellesFiscaux.montant("DGE".equals(attendu) ? rattachementCentre.seuilDge() : rattachementCentre.seuilSre()) + ")";
        tracerCentre(c, "PASSAGE_AUTOMATIQUE_CENTRE", null, LocalDate.now(),
                ancien, nouveau, motif, null);
        notifier(c, "Changement de centre fiscal : " + nouveau.getNom(),
                "Votre chiffre d'affaires déclaré (" + LibellesFiscaux.montant(caAnnuel) + ") relève désormais du "
                        + nouveau.getNom() + ". Votre dossier y est transféré à compter du " + LibellesFiscaux.date(LocalDate.now())
                        + (nouveau.getAdresse() != null ? " (adresse : " + nouveau.getAdresse() + ")" : "")
                        + ". Vos démarches au guichet se font désormais dans ce centre.");
    }

    /** Transfert vers un autre centre (baisse du CA justifiée), enregistré par le chef du centre actuel. */
    @Transactional
    public DossierFiscalDTO changerCentre(String nif, OperationDossierRequest r) {
        Contribuable c = contribuable(nif);
        AgentDgi chef = chefDuCentre(r, c);
        if (r.codeCentre() == null || r.codeCentre().isBlank()) throw new RegleMetierException("Choisissez le nouveau centre.");
        CentreFiscal nouveau = centreFiscalRepository.findByCode(r.codeCentre())
                .filter(cf -> !Boolean.FALSE.equals(cf.getEstActif()))
                .orElseThrow(() -> new RegleMetierException("Centre fiscal introuvable ou fermé : " + r.codeCentre()));
        CentreFiscal ancien = c.getCentreFiscal();
        if (ancien != null && ancien.getIdCentreFiscal().equals(nouveau.getIdCentreFiscal())) {
            throw new RegleMetierException("Le contribuable est déjà rattaché à ce centre.");
        }
        LocalDate effet = obligatoire(r.dateEffet(), "la date d'effet");
        c.setCentreFiscal(nouveau);
        contribuableRepository.save(c);
        tracerCentre(c, "CHANGEMENT_CENTRE", chef, effet, ancien, nouveau,
                motif(r), referenceDossier(r));
        notifier(c, "Changement de centre fiscal : " + nouveau.getNom(),
                "Votre centre fiscal a enregistré le transfert de votre dossier vers le " + nouveau.getNom()
                        + " à compter du " + LibellesFiscaux.date(effet)
                        + (nouveau.getAdresse() != null ? " (adresse : " + nouveau.getAdresse() + ")" : "") + ".");
        return dossier(nif);
    }

    private void tracerCentre(Contribuable c, String type, AgentDgi agent, LocalDate effet,
                              CentreFiscal ancien, CentreFiscal nouveau, String motif, String pieces) {
        AffectationContribuable t = new AffectationContribuable();
        t.setContribuable(c);
        t.setTypeOperation(typeOperation(type));
        t.setAgent(agent);
        t.setDateChangement(LocalDateTime.now());
        t.setDateEffet(effet);
        t.setAncienCentre(ancien);
        t.setNouveauCentre(nouveau);
        t.setMotif(motif);
        t.setReferenceDossier(pieces);
        affectationRepository.save(t);
    }

    // ===================== Outils =====================

    /** Ferme les impôts de l'ancien régime la veille de l'effet et ouvre ceux du nouveau. */
    private void basculerRegime(Contribuable c, RegimeFiscal nouveau, LocalDate effet) {
        List<String> nouveaux = CalculImpot.impotsDuRegime(nouveau.getCode());
        for (Assujettissement a : assujettissementRepository.findByContribuable(c)) {
            String code = a.getTypeImpots().getCode();
            if (!IMPOTS_DU_REGIME.contains(code) || nouveaux.contains(code) || !a.estOuverte()) continue;
            verifierAucuneDeclarationApres(c, a.getTypeImpots(), effet);
            fermer(a, effet.minusDays(1));
        }
        for (String code : nouveaux) {
            boolean dejaOuvert = assujettissementRepository.findByContribuable(c).stream()
                    .anyMatch(a -> a.getTypeImpots().getCode().equals(code) && a.estOuverte());
            if (!dejaOuvert) ouvrir(c, typeImpot(code), effet);
        }
        c.setRegimeFiscal(nouveau);
        contribuableRepository.save(c);
    }

    /** On ne ferme pas un impôt déjà déclaré pour une période postérieure à la date d'effet. */
    private void verifierAucuneDeclarationApres(Contribuable c, TypeImpots type, LocalDate effet) {
        boolean conflit = declarationRepository.findByContribuableNif(c.getNif()).stream()
                .filter(d -> d.getTypeImpots() != null && d.getTypeImpots().getCode().equals(type.getCode()))
                .anyMatch(d -> !debutPeriode(d.getPeriode(), d.getAnnee()).isBefore(effet));
        if (conflit) {
            throw new RegleMetierException("Le contribuable a déjà déclaré l'impôt " + type.getCode()
                    + " pour une période à partir du " + LibellesFiscaux.date(effet) + " : choisissez une date d'effet postérieure.");
        }
    }

    private static LocalDate debutPeriode(String periode, Integer annee) {
        if (periode != null && periode.startsWith("M")) return YearMonth.of(annee, Integer.parseInt(periode.substring(1))).atDay(1);
        return LocalDate.of(annee, 1, 1);
    }

    private void fermer(Assujettissement a, LocalDate fin) {
        if (a.getDateDebut().isAfter(fin)) {
            a.setEstActif(false); // jamais commencé : annulé, aucune période due
        } else if (a.getDateFin() == null || a.getDateFin().isAfter(fin)) {
            a.setDateFin(fin);    // reste actif : les périodes jusqu'à la fin restent dues
        }
        assujettissementRepository.save(a);
    }

    private void ouvrir(Contribuable c, TypeImpots type, LocalDate debut) {
        Assujettissement a = new Assujettissement();
        a.setContribuable(c);
        a.setTypeImpots(type);
        a.setDateDebut(debut);
        a.setEstActif(true);
        assujettissementRepository.save(a);
    }

    private void tracer(Contribuable c, String type, AgentDgi agent, LocalDate effet,
                        RegimeFiscal ancien, RegimeFiscal nouveau, TypeImpots impot, String motif, String pieces) {
        AffectationContribuable t = new AffectationContribuable();
        t.setContribuable(c);
        t.setTypeOperation(typeOperation(type));
        t.setAgent(agent);
        t.setDateChangement(LocalDateTime.now());
        t.setDateEffet(effet);
        t.setAncienRegime(ancien);
        t.setNouveauRegime(nouveau);
        t.setTypeImpots(impot);
        t.setMotif(motif);
        t.setReferenceDossier(pieces);
        affectationRepository.save(t);
    }

    private void notifier(Contribuable c, String titre, String message) {
        TypeNotification type = typeNotificationRepository.findByCode("INFORMATION")
                .orElseThrow(() -> new IllegalStateException("Type de notification INFORMATION absent (data.sql)"));
        Notification n = new Notification();
        n.setContribuable(c);
        n.setTypeNotification(type);
        n.setDateEnvoi(LocalDateTime.now());
        n.setTitre(titre);
        n.setMessage(message);
        notificationRepository.save(n);
    }

    /** Seul un chef de centre, et seulement pour un contribuable de son propre centre. */
    private AgentDgi chefDuCentre(OperationDossierRequest r, Contribuable c) {
        String matricule = com.dgi.recouvrement.securite.SessionCourante.matriculeAgent(r != null ? r.matriculeAgent() : null);
        if (matricule == null || matricule.isBlank()) {
            throw new RegleMetierException("Le chef de centre qui enregistre le changement doit être identifié.");
        }
        AgentDgi agent = agentDgiRepository.findByMatricule(matricule)
                .orElseThrow(() -> new RegleMetierException("Agent introuvable : " + matricule));
        if (agent.getRoleAgent() == null || !"CHEF_CENTRE".equals(agent.getRoleAgent().getCode())) {
            throw new RegleMetierException("Seul un chef de centre peut modifier le régime ou les assujettissements.");
        }
        if (agent.getCentreFiscal() == null || c.getCentreFiscal() == null
                || !agent.getCentreFiscal().getIdCentreFiscal().equals(c.getCentreFiscal().getIdCentreFiscal())) {
            throw new RegleMetierException("Ce contribuable relève d'un autre centre fiscal ("
                    + (c.getCentreFiscal() != null ? c.getCentreFiscal().getNom() : "?") + ") : seul son chef de centre peut modifier son dossier.");
        }
        return agent;
    }

    private static String motif(OperationDossierRequest r) {
        if (r.motif() == null || r.motif().isBlank()) throw new RegleMetierException("Le motif est obligatoire.");
        return r.motif().trim();
    }

    /** N° du dossier papier où le chef a archivé les pièces signées : le lien entre l'application et les preuves. */
    private static String referenceDossier(OperationDossierRequest r) {
        if (r.referenceDossier() == null || r.referenceDossier().isBlank()) {
            throw new RegleMetierException("Indiquez le n° du dossier papier où sont archivées les pièces signées.");
        }
        return r.referenceDossier().trim();
    }

    private TypeOperation typeOperation(String code) {
        return typeOperationRepository.findByCode(code)
                .orElseThrow(() -> new IllegalStateException("Type d'opération " + code
                        + " absent : lancer database/migration_types_operation.sql"));
    }

    private static <T> T obligatoire(T valeur, String nom) {
        if (valeur == null) throw new RegleMetierException("Indiquez " + nom + ".");
        return valeur;
    }

    private static boolean estCesse(Contribuable c) {
        return c.getStatutContribuable() != null && "CESSATION".equals(c.getStatutContribuable().getCode());
    }

    private static String libelle(RegimeFiscal r) {
        return r != null ? r.getLibelle() : "—";
    }

    private TypeImpots impotHorsRegime(String code) {
        if (code == null || code.isBlank()) throw new RegleMetierException("Choisissez l'impôt.");
        if (IMPOTS_DU_REGIME.contains(code)) {
            throw new RegleMetierException("L'impôt " + code + " dépend du régime : utilisez « Changer de régime ».");
        }
        return typeImpot(code);
    }

    private TypeImpots typeImpot(String code) {
        return typeImpotsRepository.findByCode(code)
                .orElseThrow(() -> new RegleMetierException("Impôt inconnu : " + code));
    }

    private RegimeFiscal regime(String code) {
        if (code == null || code.isBlank()) throw new RegleMetierException("Choisissez le régime.");
        return regimeFiscalRepository.findByCode(code)
                .orElseThrow(() -> new RegleMetierException("Régime inconnu : " + code));
    }

    private StatutContribuable statut(String code) {
        return statutRepository.findByCode(code)
                .orElseThrow(() -> new IllegalStateException("Statut " + code + " absent (data.sql)"));
    }

    private Contribuable contribuable(String nif) {
        return contribuableRepository.findByNif(nif)
                .orElseThrow(() -> new RegleMetierException("Aucun contribuable avec le NIF " + nif + "."));
    }

    private MouvementDTO versDto(AffectationContribuable t) {
        AgentDgi a = t.getAgent();
        TypeOperation type = t.getTypeOperation();
        return new MouvementDTO(t.getId(), t.getDateChangement(), type.getCode(), type.getLibelle(),
                type.isAutomatique() ? "AUTOMATIQUE" : "CHEF_CENTRE", t.getDateEffet(),
                t.getContribuable().getNif(), t.getContribuable().getRaisonSociale(),
                t.getAncienRegime() != null ? t.getAncienRegime().getCode() : null,
                t.getNouveauRegime() != null ? t.getNouveauRegime().getCode() : null,
                t.getTypeImpots() != null ? t.getTypeImpots().getCode() : null,
                t.getMotif(), t.getReferenceDossier(),
                t.getAncienCentre() != null ? t.getAncienCentre().getNom() : null,
                t.getNouveauCentre() != null ? t.getNouveauCentre().getNom() : null,
                a != null ? a.getMatricule() : null, a != null ? a.getNom() + " " + a.getPrenom() : null);
    }
}
