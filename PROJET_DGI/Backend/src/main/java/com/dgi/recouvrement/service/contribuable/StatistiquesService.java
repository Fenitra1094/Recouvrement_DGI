package com.dgi.recouvrement.service.contribuable;

import com.dgi.recouvrement.config.PenaliteProperties;
import com.dgi.recouvrement.dto.contribuable.DashboardSummaryDTO;
import com.dgi.recouvrement.dto.contribuable.DashboardSummaryDTO.EcheanceDTO;
import com.dgi.recouvrement.dto.contribuable.StatistiquesDTO;
import com.dgi.recouvrement.dto.contribuable.StatistiquesDTO.CoutAttenteDTO;
import com.dgi.recouvrement.dto.contribuable.StatistiquesDTO.ImpotDTO;
import com.dgi.recouvrement.dto.contribuable.StatistiquesDTO.LigneCoutDTO;
import com.dgi.recouvrement.dto.contribuable.StatistiquesDTO.MoisDTO;
import com.dgi.recouvrement.dto.contribuable.StatistiquesDTO.PrevisionDTO;
import com.dgi.recouvrement.entity.Assujettissement;
import com.dgi.recouvrement.entity.Contribuable;
import com.dgi.recouvrement.entity.Declaration;
import com.dgi.recouvrement.entity.Paiement;
import com.dgi.recouvrement.entity.TypeImpots;
import com.dgi.recouvrement.exception.RegleMetierException;
import com.dgi.recouvrement.repository.AssujettissementRepository;
import com.dgi.recouvrement.repository.ContribuableRepository;
import com.dgi.recouvrement.repository.DeclarationRepository;
import com.dgi.recouvrement.repository.PaiementRepository;
import com.dgi.recouvrement.service.declaration.CalculImpot;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Statistiques d'aide à la décision pour le contribuable :
 * - bilan de l'année (dû, versé, pénalités subies) et ponctualité ;
 * - évolution mois par mois et répartition par impôt, comparée à l'année précédente ;
 * - coût de l'attente : de combien la pénalité augmente, et à quelle date, si rien n'est payé ;
 * - prévision des prochaines échéances, estimées d'après les dernières déclarations.
 * Les montants dus et les statuts viennent du même calcul que le tableau de bord (CalculEcheance).
 */
@Service
public class StatistiquesService {

    /** Horizon de la prévision des échéances à venir. */
    private static final int HORIZON_PREVISION_MOIS = 6;
    /** Nombre de déclarations récentes servant à estimer une échéance future. */
    private static final int REFERENCES_ESTIMATION = 3;

    private final ContribuableRepository contribuableRepository;
    private final DeclarationRepository declarationRepository;
    private final PaiementRepository paiementRepository;
    private final AssujettissementRepository assujettissementRepository;
    private final DashboardService dashboardService;
    private final CalculEcheance calculEcheance;
    private final CalculImpot calculImpot;
    private final PenaliteProperties penalites;

    public StatistiquesService(ContribuableRepository contribuableRepository,
                               DeclarationRepository declarationRepository,
                               PaiementRepository paiementRepository,
                               AssujettissementRepository assujettissementRepository,
                               DashboardService dashboardService,
                               CalculEcheance calculEcheance,
                               CalculImpot calculImpot,
                               PenaliteProperties penalites) {
        this.contribuableRepository = contribuableRepository;
        this.declarationRepository = declarationRepository;
        this.paiementRepository = paiementRepository;
        this.assujettissementRepository = assujettissementRepository;
        this.dashboardService = dashboardService;
        this.calculEcheance = calculEcheance;
        this.calculImpot = calculImpot;
        this.penalites = penalites;
    }

    @Transactional(readOnly = true)
    public StatistiquesDTO getStatistiques(String nif, Integer anneeDemandee) {
        LocalDate aujourdHui = LocalDate.now();
        Contribuable contribuable = contribuableRepository.findByNif(nif)
                .orElseThrow(() -> new RegleMetierException("Contribuable introuvable pour le NIF " + nif + "."));

        List<Declaration> declarations = declarationRepository.findByContribuableNif(nif);
        // Seuls les paiements validés comptent (un chèque en attente ou rejeté ne règle rien)
        List<Paiement> paiements = paiementRepository.findByBordereauDeclarationContribuableNif(nif).stream()
                .filter(p -> p.getStatutPaiement() != null && "VALIDE".equalsIgnoreCase(p.getStatutPaiement().getLibelle()))
                .toList();
        Map<Long, List<Paiement>> paiementsParDeclaration = paiements.stream()
                .collect(Collectors.groupingBy(p -> p.getBordereau().getDeclaration().getId()));

        // Situation du jour : même calcul que le tableau de bord (pénalités, reste à payer, statut)
        DashboardSummaryDTO tableauDeBord = dashboardService.getDashboardByNif(nif, aujourdHui);
        List<EcheanceDTO> echeances = tableauDeBord.getEcheances() != null ? tableauDeBord.getEcheances() : List.of();
        Map<Long, EcheanceDTO> echeanceParDeclaration = echeances.stream()
                .filter(e -> e.getIdDeclaration() != null)
                .collect(Collectors.toMap(EcheanceDTO::getIdDeclaration, e -> e, (a, b) -> a));

        // ---- Années disponibles ----
        TreeSet<Integer> annees = new TreeSet<>(Comparator.reverseOrder());
        annees.add(aujourdHui.getYear());
        declarations.stream().map(Declaration::getDateLimitePaiement).filter(Objects::nonNull)
                .forEach(d -> annees.add(d.getYear()));
        paiements.stream().map(Paiement::getDatePaiement).filter(Objects::nonNull).forEach(d -> annees.add(d.getYear()));
        int annee = anneeDemandee != null ? anneeDemandee : aujourdHui.getYear();

        List<Declaration> deLAnnee = declarations.stream()
                .filter(d -> d.getDateLimitePaiement() != null && d.getDateLimitePaiement().getYear() == annee)
                .toList();

        // ---- Bilan de l'année ----
        BigDecimal totalDu = BigDecimal.ZERO;
        BigDecimal principalRegle = BigDecimal.ZERO;
        BigDecimal penalitesPayees = BigDecimal.ZERO;
        int echues = 0, aTemps = 0, enRetard = 0, nonReglees = 0;
        long sommeDelais = 0;
        int nbDelais = 0;

        for (Declaration d : deLAnnee) {
            BigDecimal principal = nz(d.getMontantPrincipal());
            List<Paiement> ps = paiementsParDeclaration.getOrDefault(d.getId(), List.of()).stream()
                    .sorted(Comparator.comparing(Paiement::getDatePaiement)).toList();
            BigDecimal paye = ps.stream().map(p -> nz(p.getMontantPayes())).reduce(BigDecimal.ZERO, BigDecimal::add);
            LocalDate dernierPaiement = ps.isEmpty() ? null : ps.get(ps.size() - 1).getDatePaiement();

            // Les versements règlent d'abord les pénalités, puis le principal (même règle que CalculEcheance)
            BigDecimal penalitesImputees = dernierPaiement == null ? BigDecimal.ZERO
                    : paye.min(calculEcheance.penalitesBrutes(d, dernierPaiement));
            totalDu = totalDu.add(principal);
            principalRegle = principalRegle.add(paye.subtract(penalitesImputees).min(principal).max(BigDecimal.ZERO));
            penalitesPayees = penalitesPayees.add(penalitesImputees);

            if (d.getDateLimitePaiement().isAfter(aujourdHui)) continue; // pas encore échue
            echues++;
            EcheanceDTO e = echeanceParDeclaration.get(d.getId());
            boolean reglee = e != null && "PAYEE".equals(e.getStatut());
            if (!reglee) {
                nonReglees++;
                continue;
            }
            // Rien à payer (crédit de TVA, IRSA nul) : à temps par définition
            LocalDate dateReglement = principal.signum() == 0 || dernierPaiement == null
                    ? d.getDateLimitePaiement() : dernierPaiement;
            long delai = ChronoUnit.DAYS.between(d.getDateLimitePaiement(), dateReglement);
            if (delai <= 0) aTemps++; else enRetard++;
            if (principal.signum() > 0 && dernierPaiement != null) {
                sommeDelais += delai;
                nbDelais++;
            }
        }

        // Obligations de l'année jamais déclarées (échues), comptées comme non réglées
        int nonDeclarees = (int) echeances.stream()
                .filter(e -> "NON_DECLAREE".equals(e.getStatut()) && e.getDateLimite() != null
                        && e.getDateLimite().getYear() == annee && !e.getDateLimite().isAfter(aujourdHui))
                .count();
        echues += nonDeclarees;

        int tauxReglement = pourcentage(principalRegle, totalDu);
        int tauxPonctualite = echues == 0 ? 100 : Math.round(aTemps * 100f / echues);
        Integer delaiMoyen = nbDelais == 0 ? null : Math.round((float) sommeDelais / nbDelais);

        // ---- Versements de l'année (date du paiement) ----
        BigDecimal totalVerse = paiements.stream()
                .filter(p -> p.getDatePaiement() != null && p.getDatePaiement().getYear() == annee)
                .map(p -> nz(p.getMontantPayes())).reduce(BigDecimal.ZERO, BigDecimal::add);

        // ---- Mois par mois ----
        List<MoisDTO> mois = new ArrayList<>();
        for (int m = 1; m <= 12; m++) {
            final int mm = m;
            BigDecimal du = deLAnnee.stream().filter(d -> d.getDateLimitePaiement().getMonthValue() == mm)
                    .map(d -> nz(d.getMontantPrincipal())).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal verse = paiements.stream()
                    .filter(p -> p.getDatePaiement() != null && p.getDatePaiement().getYear() == annee
                            && p.getDatePaiement().getMonthValue() == mm)
                    .map(p -> nz(p.getMontantPayes())).reduce(BigDecimal.ZERO, BigDecimal::add);
            mois.add(new MoisDTO(m, du, verse));
        }

        // ---- Par impôt, comparé à l'année précédente ----
        Map<String, BigDecimal> parImpotN = sommeParImpot(declarations, annee);
        Map<String, BigDecimal> parImpotN1 = sommeParImpot(declarations, annee - 1);
        Map<String, String> libelles = new HashMap<>();
        declarations.stream().filter(d -> d.getTypeImpots() != null)
                .forEach(d -> libelles.putIfAbsent(d.getTypeImpots().getCode(), d.getTypeImpots().getLibelle()));
        Set<String> codes = new TreeSet<>(parImpotN.keySet());
        codes.addAll(parImpotN1.keySet());
        final BigDecimal totalAnnee = totalDu;
        List<ImpotDTO> parImpot = codes.stream().map(code -> {
                    BigDecimal n = parImpotN.getOrDefault(code, BigDecimal.ZERO);
                    BigDecimal n1 = parImpotN1.getOrDefault(code, BigDecimal.ZERO);
                    Integer evolution = n1.signum() == 0 ? null
                            : n.subtract(n1).multiply(BigDecimal.valueOf(100)).divide(n1, 0, RoundingMode.HALF_UP).intValue();
                    return new ImpotDTO(code, libelles.getOrDefault(code, code), n, n1, evolution, pourcentage(n, totalAnnee));
                })
                .sorted(Comparator.comparing(ImpotDTO::montant).reversed())
                .toList();

        List<PrevisionDTO> previsions = previsions(contribuable, declarations, aujourdHui);
        BigDecimal totalPrevu = previsions.stream().map(PrevisionDTO::montantEstime).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return new StatistiquesDTO(annee, new ArrayList<>(annees),
                totalDu, totalVerse, penalitesPayees, tauxReglement,
                echues, aTemps, enRetard, nonReglees, nonDeclarees, tauxPonctualite, delaiMoyen,
                mois, parImpot,
                coutAttente(echeances, aujourdHui),
                previsions, totalPrevu);
    }

    /**
     * Pour chaque obligation non réglée : de combien la pénalité augmentera à sa prochaine hausse.
     * La pénalité porte sur le principal déclaré (principal x taux par mois de retard, comme CalculEcheance).
     */
    private CoutAttenteDTO coutAttente(List<EcheanceDTO> echeances, LocalDate aujourdHui) {
        BigDecimal taux = penalites.getTauxMensuel();
        BigDecimal reste = BigDecimal.ZERO, penalitesEnCours = BigDecimal.ZERO, hausseTotale = BigDecimal.ZERO;
        LocalDate prochaine = null;
        List<LigneCoutDTO> lignes = new ArrayList<>();

        for (EcheanceDTO e : echeances) {
            String statut = e.getStatut();
            // Payée, jamais déclarée (montant inconnu) ou chèque en attente (pénalités figées) : rien ne court
            if (statut == null || "PAYEE".equals(statut) || "NON_DECLAREE".equals(statut)
                    || "EN_ATTENTE_ENCAISSEMENT".equals(statut)) continue;
            if (e.getResteAPayer() == null || e.getResteAPayer().signum() <= 0 || e.getDateLimite() == null) continue;

            reste = reste.add(e.getResteAPayer());
            penalitesEnCours = penalitesEnCours.add(nz(e.getPenalites()));
            LocalDate dateHausse = calculEcheance.prochaineHaussePenalite(e.getDateLimite(), aujourdHui);
            BigDecimal hausse = dateHausse == null ? BigDecimal.ZERO
                    : nz(e.getMontantInitial()).multiply(taux).setScale(2, RoundingMode.HALF_UP);
            hausseTotale = hausseTotale.add(hausse);
            if (dateHausse != null && (prochaine == null || dateHausse.isBefore(prochaine))) prochaine = dateHausse;
            lignes.add(new LigneCoutDTO(e.getImpot(), e.getPeriode(), e.getAnnee(), e.getDateLimite(), statut,
                    e.getResteAPayer(), hausse, dateHausse));
        }
        lignes.sort(Comparator.comparing(LigneCoutDTO::dateHausse, Comparator.nullsLast(Comparator.naturalOrder())));
        return new CoutAttenteDTO(reste, penalitesEnCours, hausseTotale, prochaine, lignes);
    }

    /**
     * Échéances des prochains mois pour les impôts auxquels le contribuable est assujetti, pas encore déclarées.
     * Montant estimé = moyenne des dernières déclarations du même impôt (aucune estimation sans historique).
     */
    private List<PrevisionDTO> previsions(Contribuable contribuable, List<Declaration> declarations, LocalDate aujourdHui) {
        LocalDate fin = aujourdHui.plusMonths(HORIZON_PREVISION_MOIS);
        Set<String> dejaDeclarees = declarations.stream().filter(d -> d.getTypeImpots() != null)
                .map(d -> d.getTypeImpots().getCode() + "|" + d.getPeriode() + "|" + d.getAnnee())
                .collect(Collectors.toSet());
        List<PrevisionDTO> lignes = new ArrayList<>();

        for (Assujettissement a : assujettissementRepository.findByContribuableAndEstActifTrue(contribuable)) {
            TypeImpots type = a.getTypeImpots();
            if (type == null || type.getEcheanceJour() == null) continue;
            boolean mensuel = "MENSUELLE".equalsIgnoreCase(type.getPeriodicite());
            Estimation estimation = estimer(declarations, type.getCode());

            List<String[]> periodes = new ArrayList<>(); // {periode, annee}
            if (mensuel) {
                YearMonth debut = YearMonth.from(aujourdHui).minusMonths(3);
                for (int i = 0; i <= HORIZON_PREVISION_MOIS + 3; i++) {
                    YearMonth ym = debut.plusMonths(i);
                    periodes.add(new String[]{String.format("M%02d", ym.getMonthValue()), String.valueOf(ym.getYear())});
                }
            } else {
                for (int exercice = aujourdHui.getYear() - 1; exercice <= aujourdHui.getYear(); exercice++) {
                    periodes.add(new String[]{"A" + exercice, String.valueOf(exercice)});
                }
            }

            for (String[] p : periodes) {
                int anneePeriode = Integer.parseInt(p[1]);
                // La période doit tomber dans l'assujettissement (changement de régime, fin d'impôt, cessation)
                LocalDate debutPeriode = mensuel ? YearMonth.of(anneePeriode, Integer.parseInt(p[0].substring(1))).atDay(1)
                        : LocalDate.of(anneePeriode, 1, 1);
                LocalDate finPeriode = mensuel ? YearMonth.from(debutPeriode).atEndOfMonth() : LocalDate.of(anneePeriode, 12, 31);
                if (!a.couvre(debutPeriode, finPeriode)) continue;
                LocalDate dateLimite;
                try {
                    dateLimite = calculImpot.dateLimite(type, p[0], anneePeriode);
                } catch (IllegalStateException ex) {
                    continue; // échéance non paramétrée pour cet impôt
                }
                if (dateLimite.isBefore(aujourdHui) || dateLimite.isAfter(fin)) continue;
                if (dejaDeclarees.contains(type.getCode() + "|" + p[0] + "|" + anneePeriode)) continue;
                lignes.add(new PrevisionDTO(type.getCode(), p[0], anneePeriode, dateLimite,
                        estimation.montant(), estimation.nbReferences()));
            }
        }
        lignes.sort(Comparator.comparing(PrevisionDTO::dateLimite).thenComparing(PrevisionDTO::impot));
        return lignes;
    }

    private record Estimation(BigDecimal montant, int nbReferences) {}

    private Estimation estimer(List<Declaration> declarations, String codeImpot) {
        List<BigDecimal> derniers = declarations.stream()
                .filter(d -> d.getTypeImpots() != null && codeImpot.equals(d.getTypeImpots().getCode()))
                .filter(d -> d.getDateLimitePaiement() != null)
                .sorted(Comparator.comparing(Declaration::getDateLimitePaiement).reversed())
                .limit(REFERENCES_ESTIMATION)
                .map(d -> nz(d.getMontantPrincipal()))
                .toList();
        if (derniers.isEmpty()) return new Estimation(null, 0);
        BigDecimal somme = derniers.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Estimation(somme.divide(BigDecimal.valueOf(derniers.size()), 0, RoundingMode.HALF_UP), derniers.size());
    }

    private static Map<String, BigDecimal> sommeParImpot(List<Declaration> declarations, int annee) {
        return declarations.stream()
                .filter(d -> d.getTypeImpots() != null && d.getDateLimitePaiement() != null
                        && d.getDateLimitePaiement().getYear() == annee)
                .collect(Collectors.groupingBy(d -> d.getTypeImpots().getCode(),
                        Collectors.reducing(BigDecimal.ZERO, d -> nz(d.getMontantPrincipal()), BigDecimal::add)));
    }

    private static int pourcentage(BigDecimal part, BigDecimal total) {
        if (total == null || total.signum() == 0) return 0;
        return Math.min(100, part.multiply(BigDecimal.valueOf(100)).divide(total, 0, RoundingMode.HALF_UP).intValue());
    }

    private static BigDecimal nz(BigDecimal v) {
        return v != null ? v : BigDecimal.ZERO;
    }
}
