package com.dgi.recouvrement.service.declaration;

import com.dgi.recouvrement.config.ImpotProperties;
import com.dgi.recouvrement.entity.CentreFiscal;
import com.dgi.recouvrement.repository.CentreFiscalRepository;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;

/**
 * Centre fiscal de rattachement selon le chiffre d'affaires annuel (seuils dans config/impots.properties) :
 * CF sous 200 millions, SRE de 200 millions à moins de 4 milliards, DGE à partir de 4 milliards.
 * Le niveau d'un centre se lit sur le début de son code : CF_..., SRE_..., DGE_...
 */
@Component
public class RattachementCentre {

    public static final List<String> NIVEAUX = List.of("CF", "SRE", "DGE");

    private final ImpotProperties props;
    private final CentreFiscalRepository centreFiscalRepository;

    public RattachementCentre(ImpotProperties props, CentreFiscalRepository centreFiscalRepository) {
        this.props = props;
        this.centreFiscalRepository = centreFiscalRepository;
    }

    /** CF, SRE ou DGE selon le chiffre d'affaires annuel. */
    public String niveauPourCa(BigDecimal chiffreAffaires) {
        BigDecimal ca = chiffreAffaires != null ? chiffreAffaires : BigDecimal.ZERO;
        if (ca.compareTo(props.getSeuilCentreDge()) >= 0) return "DGE";
        if (ca.compareTo(props.getSeuilCentreSre()) >= 0) return "SRE";
        return "CF";
    }

    public static String niveau(CentreFiscal c) {
        if (c == null || c.getCode() == null) return null;
        String prefixe = c.getCode().split("_")[0].toUpperCase();
        return NIVEAUX.contains(prefixe) ? prefixe : null;
    }

    /** Rang du niveau (CF = 0, SRE = 1, DGE = 2) ; -1 si inconnu. */
    public static int rang(String niveau) {
        return niveau == null ? -1 : NIVEAUX.indexOf(niveau);
    }

    /** Centre actif du niveau demandé, de préférence dans la région donnée. */
    public CentreFiscal centre(String niveau, String regionPreferee) {
        List<CentreFiscal> candidats = centreFiscalRepository.findAll().stream()
                .filter(c -> !Boolean.FALSE.equals(c.getEstActif()) && niveau.equals(niveau(c)))
                .sorted(Comparator.comparing(CentreFiscal::getIdCentreFiscal))
                .toList();
        return candidats.stream()
                .filter(c -> regionPreferee != null && regionPreferee.equalsIgnoreCase(c.getRegion()))
                .findFirst()
                .orElse(candidats.isEmpty() ? null : candidats.get(0));
    }

    public BigDecimal seuilSre() { return props.getSeuilCentreSre(); }
    public BigDecimal seuilDge() { return props.getSeuilCentreDge(); }
}
