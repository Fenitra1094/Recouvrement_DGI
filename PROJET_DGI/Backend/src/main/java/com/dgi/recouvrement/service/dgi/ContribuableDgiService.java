package com.dgi.recouvrement.service.dgi;

import com.dgi.recouvrement.dto.NotificationDTO;
import com.dgi.recouvrement.dto.contribuable.DashboardSummaryDTO;
import com.dgi.recouvrement.dto.contribuable.DashboardSummaryDTO.EcheanceDTO;
import com.dgi.recouvrement.dto.dgi.ContribuableDgiDTO.FicheDTO;
import com.dgi.recouvrement.dto.dgi.ContribuableDgiDTO.LigneDTO;
import com.dgi.recouvrement.dto.dgi.ContribuableDgiDTO.PaiementDTO;
import com.dgi.recouvrement.entity.Contribuable;
import com.dgi.recouvrement.entity.Declaration;
import com.dgi.recouvrement.entity.Paiement;
import com.dgi.recouvrement.exception.RegleMetierException;
import com.dgi.recouvrement.repository.ContribuableRepository;
import com.dgi.recouvrement.repository.PaiementRepository;
import com.dgi.recouvrement.service.contribuable.DashboardService;
import com.dgi.recouvrement.service.contribuable.NotificationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;

/**
 * Liste et fiche des contribuables pour la DGI.
 * La situation et les montants viennent du même calcul que l'espace contribuable (DashboardService / CalculEcheance).
 */
@Service
public class ContribuableDgiService {

    private final ContribuableRepository contribuableRepository;
    private final PaiementRepository paiementRepository;
    private final DashboardService dashboardService;
    private final NotificationService notificationService;
    private final DossierFiscalService dossierFiscalService;

    public ContribuableDgiService(ContribuableRepository contribuableRepository, PaiementRepository paiementRepository,
                                  DashboardService dashboardService, NotificationService notificationService,
                                  DossierFiscalService dossierFiscalService) {
        this.contribuableRepository = contribuableRepository;
        this.paiementRepository = paiementRepository;
        this.dashboardService = dashboardService;
        this.notificationService = notificationService;
        this.dossierFiscalService = dossierFiscalService;
    }

    @Transactional(readOnly = true)
    public List<LigneDTO> liste() {
        return contribuableRepository.findAll().stream()
                .filter(com.dgi.recouvrement.securite.SessionCourante::dansMonCentre) // un agent ne voit que les contribuables de son centre
                .map(c -> ligne(c, dashboardService.getDashboardByNif(c.getNif())))
                .sorted(Comparator.comparing(LigneDTO::resteAPayer).reversed().thenComparing(LigneDTO::raisonSociale))
                .toList();
    }

    @Transactional(readOnly = true)
    public FicheDTO fiche(String nif) {
        Contribuable c = contribuableRepository.findByNif(nif)
                .orElseThrow(() -> new RegleMetierException("Aucun contribuable avec le NIF " + nif + "."));
        DashboardSummaryDTO s = dashboardService.getDashboardByNif(nif);

        List<PaiementDTO> paiements = paiementRepository.findByBordereauDeclarationContribuableNif(nif).stream()
                .sorted(Comparator.comparing(Paiement::getDatePaiement, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(p -> {
                    Declaration d = p.getBordereau().getDeclaration();
                    return new PaiementDTO(p.getDatePaiement(), p.getReferenceTransaction(), p.getBordereau().getReferenceBv(),
                            p.getModePaiement() != null ? p.getModePaiement().getLibelle() : null,
                            d.getTypeImpots() != null ? d.getTypeImpots().getCode() : null, d.getPeriode(), d.getAnnee(),
                            p.getMontantPayes(), p.getStatutPaiement() != null ? p.getStatutPaiement().getLibelle() : null,
                            p.getAgent() != null ? p.getAgent().getMatricule() : null);
                })
                .toList();

        List<NotificationDTO> relances = notificationService.getNotificationsByNif(nif).stream()
                .filter(n -> "RELANCE".equals(n.type()))
                .toList();

        return new FicheDTO(ligne(c, s), c.getAdresse(), c.getChiffreAffairesAnnuel(),
                c.getRegimeFiscal() != null ? c.getRegimeFiscal().getLibelle() : null,
                nz(s.getSoldePrincipal()), nz(s.getSoldePenalites()), nz(s.getTotalPaye()),
                s.getEcheances() != null ? s.getEcheances() : List.of(), paiements, relances,
                dossierFiscalService.dossier(nif));
    }

    private static LigneDTO ligne(Contribuable c, DashboardSummaryDTO s) {
        List<EcheanceDTO> ech = s.getEcheances() != null ? s.getEcheances() : List.of();
        return new LigneDTO(c.getNif(), c.getRaisonSociale(),
                c.getCentreFiscal() != null ? c.getCentreFiscal().getCode() : null,
                c.getCentreFiscal() != null ? c.getCentreFiscal().getNom() : null,
                c.getRegimeFiscal() != null ? c.getRegimeFiscal().getCode() : null,
                c.getStatutContribuable() != null ? c.getStatutContribuable().getCode() : null,
                c.getStatutContribuable() != null ? c.getStatutContribuable().getLibelle() : null,
                s.getStatutGlobal(), nz(s.getSoldeTotal()),
                (int) ech.stream().filter(e -> "EN_RETARD".equals(e.getStatut())).count(),
                (int) ech.stream().filter(e -> "NON_DECLAREE".equals(e.getStatut())).count(),
                ech.stream().filter(e -> !"PAYEE".equals(e.getStatut())).mapToLong(EcheanceDTO::getJoursRetard).max().orElse(0),
                c.getTelephone(), c.getEmail());
    }

    private static BigDecimal nz(BigDecimal v) {
        return v != null ? v : BigDecimal.ZERO;
    }
}
