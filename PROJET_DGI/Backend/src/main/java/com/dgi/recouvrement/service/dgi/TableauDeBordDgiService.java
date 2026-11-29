package com.dgi.recouvrement.service.dgi;

import com.dgi.recouvrement.dto.contribuable.DashboardSummaryDTO.EcheanceDTO;
import com.dgi.recouvrement.dto.dgi.TableauDeBordDgiDTO;
import com.dgi.recouvrement.dto.dgi.TableauDeBordDgiDTO.AncienneteDTO;
import com.dgi.recouvrement.dto.dgi.TableauDeBordDgiDTO.CentreDTO;
import com.dgi.recouvrement.dto.dgi.TableauDeBordDgiDTO.ImpotDTO;
import com.dgi.recouvrement.entity.*;
import com.dgi.recouvrement.repository.*;
import com.dgi.recouvrement.service.contribuable.DashboardService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Tableau de bord DGI, réduit à l'essentiel du recouvrement :
 * stock de créances, encaissements et taux de recouvrement, taux de déclaration,
 * répartition du reste dû par impôt et par ancienneté.
 *
 * Filtres :
 * - centre : celui de l'agent par défaut, un centre précis, ou TOUS ;
 * - annee  : exercice = année de la date limite des obligations et année des paiements (null = toutes) ;
 * - impot  : IS, IR, TVA, IRSA (null = tous).
 */
@Service
public class TableauDeBordDgiService {

    public static final String TOUS = "TOUS";

    private final ContribuableRepository contribuableRepository;
    private final AgentDgiRepository agentDgiRepository;
    private final CentreFiscalRepository centreFiscalRepository;
    private final TypeImpotsRepository typeImpotsRepository;
    private final PaiementRepository paiementRepository;
    private final DashboardService dashboardService;

    public TableauDeBordDgiService(ContribuableRepository contribuableRepository, AgentDgiRepository agentDgiRepository,
                                   CentreFiscalRepository centreFiscalRepository, TypeImpotsRepository typeImpotsRepository,
                                   PaiementRepository paiementRepository, DashboardService dashboardService) {
        this.contribuableRepository = contribuableRepository;
        this.agentDgiRepository = agentDgiRepository;
        this.centreFiscalRepository = centreFiscalRepository;
        this.typeImpotsRepository = typeImpotsRepository;
        this.paiementRepository = paiementRepository;
        this.dashboardService = dashboardService;
    }

    @Transactional(readOnly = true)
    public TableauDeBordDgiDTO calculer(String matriculeAgent, String codeCentre, Integer annee, String impot) {
        LocalDate aujourdHui = LocalDate.now();
        String filtreImpot = impot == null || impot.isBlank() ? null : impot;

        // ---- Centre : demandé, sinon celui de l'agent ----
        CentreFiscal centreAgent = matriculeAgent == null ? null
                : agentDgiRepository.findByMatricule(matriculeAgent).map(AgentDgi::getCentreFiscal).orElse(null);
        CentreFiscal centre;
        String centreConnecte = com.dgi.recouvrement.securite.SessionCourante.centreAgent();
        if (centreConnecte != null) {
            // Un agent ou un chef de centre ne voit que son propre centre, quel que soit le filtre demandé
            centre = centreFiscalRepository.findByCode(centreConnecte).orElse(null);
            centreAgent = centre;
        }
        else if (TOUS.equalsIgnoreCase(codeCentre)) centre = null;
        else if (codeCentre != null && !codeCentre.isBlank()) centre = centreFiscalRepository.findByCode(codeCentre).orElse(null);
        else centre = centreAgent;

        List<Contribuable> contribuables = contribuableRepository.findAll().stream()
                .filter(c -> centre == null || (c.getCentreFiscal() != null
                        && c.getCentreFiscal().getIdCentreFiscal().equals(centre.getIdCentreFiscal())))
                .toList();
        Set<String> nifs = contribuables.stream().map(Contribuable::getNif).collect(Collectors.toSet());

        BigDecimal reste = BigDecimal.ZERO, penalites = BigDecimal.ZERO;
        int debiteurs = 0, echues = 0, declarees = 0;
        Map<String, BigDecimal> parImpot = new TreeMap<>();
        BigDecimal[] trancheMontant = {BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO};
        int[] trancheNombre = {0, 0, 0};
        TreeSet<Integer> annees = new TreeSet<>(Comparator.reverseOrder());
        annees.add(aujourdHui.getYear());

        for (Contribuable c : contribuables) {
            List<EcheanceDTO> echeances = Optional.ofNullable(dashboardService.getDashboardByNif(c.getNif()).getEcheances())
                    .orElse(List.of());
            BigDecimal resteContribuable = BigDecimal.ZERO;
            for (EcheanceDTO e : echeances) {
                if (e.getDateLimite() != null) annees.add(e.getDateLimite().getYear());
                if (filtreImpot != null && !filtreImpot.equals(e.getImpot())) continue;
                if (annee != null && (e.getDateLimite() == null || e.getDateLimite().getYear() != annee)) continue;

                // Civisme : obligations dont la date limite est passée
                if (e.getDateLimite() != null && !e.getDateLimite().isAfter(aujourdHui)) {
                    echues++;
                    if (!"NON_DECLAREE".equals(e.getStatut())) declarees++;
                }
                // Reste dû : par impôt et par ancienneté du retard
                BigDecimal r = nz(e.getResteAPayer());
                if ("PAYEE".equals(e.getStatut()) || r.signum() <= 0) continue;
                resteContribuable = resteContribuable.add(r);
                penalites = penalites.add(nz(e.getPenalites()));
                parImpot.merge(e.getImpot(), r, BigDecimal::add);
                int t = e.getJoursRetard() <= 90 ? 0 : e.getJoursRetard() <= 365 ? 1 : 2;
                trancheMontant[t] = trancheMontant[t].add(r);
                trancheNombre[t]++;
            }
            reste = reste.add(resteContribuable);
            if (resteContribuable.signum() > 0) debiteurs++;
        }

        BigDecimal encaisse = paiementRepository.findAll().stream()
                .filter(p -> p.getBordereau() != null && p.getDatePaiement() != null
                        && nifs.contains(p.getBordereau().getDeclaration().getContribuable().getNif())
                        && p.getStatutPaiement() != null && "VALIDE".equalsIgnoreCase(p.getStatutPaiement().getLibelle())
                        && (annee == null || p.getDatePaiement().getYear() == annee)
                        && (filtreImpot == null || (p.getBordereau().getDeclaration().getTypeImpots() != null
                            && filtreImpot.equals(p.getBordereau().getDeclaration().getTypeImpots().getCode()))))
                .map(p -> nz(p.getMontantPayes()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        final BigDecimal total = reste;
        List<ImpotDTO> impots = parImpot.entrySet().stream()
                .map(e -> new ImpotDTO(e.getKey(), e.getValue(), pct(e.getValue(), total)))
                .sorted(Comparator.comparing(ImpotDTO::montant).reversed())
                .toList();
        String[][] tranches = {{"MOINS_3_MOIS", "Moins de 3 mois"}, {"DE_3_A_12_MOIS", "De 3 à 12 mois"}, {"PLUS_1_AN", "Plus d'un an"}};
        List<AncienneteDTO> anciennete = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            anciennete.add(new AncienneteDTO(tranches[i][0], tranches[i][1], trancheMontant[i], trancheNombre[i],
                    pct(trancheMontant[i], total)));
        }

        List<CentreDTO> centres = centreFiscalRepository.findAll().stream()
                .filter(cf -> !Boolean.FALSE.equals(cf.getEstActif()))
                .sorted(Comparator.comparing(CentreFiscal::getIdCentreFiscal))
                .map(cf -> new CentreDTO(cf.getCode(), cf.getNom()))
                .toList();
        List<String> codesImpots = typeImpotsRepository.findAll().stream()
                .sorted(Comparator.comparing(TypeImpots::getIdTypesImpots))
                .map(TypeImpots::getCode).toList();

        return new TableauDeBordDgiDTO(centre != null ? centre.getNom() : "Tous les centres", aujourdHui, annee, filtreImpot,
                reste, penalites, debiteurs, contribuables.size(),
                encaisse, pct(encaisse, encaisse.add(reste)),
                echues, declarees, echues == 0 ? 100 : Math.round(declarees * 100f / echues),
                impots, anciennete,
                new ArrayList<>(annees), codesImpots, centres,
                centreAgent != null ? centreAgent.getCode() : null);
    }

    private static int pct(BigDecimal part, BigDecimal total) {
        if (total == null || total.signum() == 0) return 0;
        return part.multiply(BigDecimal.valueOf(100)).divide(total, 0, RoundingMode.HALF_UP).intValue();
    }

    private static BigDecimal nz(BigDecimal v) {
        return v != null ? v : BigDecimal.ZERO;
    }
}
