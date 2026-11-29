package com.dgi.recouvrement.securite;

import com.dgi.recouvrement.repository.ContribuableRepository;
import com.dgi.recouvrement.repository.NotificationRepository;
import com.dgi.recouvrement.repository.PaiementRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

import java.util.Map;

/**
 * Contrôle du périmètre, après l'authentification (rôle vérifié par SecurityConfig) :
 * - un contribuable n'accède qu'à SON NIF (et à ses propres notifications) ;
 * - un agent n'accède qu'aux contribuables de SON centre fiscal.
 * Le NIF est lu dans l'adresse de l'API ({nif}) ; il est comparé à celui du jeton.
 */
@Component
public class ControleAcces implements HandlerInterceptor {

    private final ContribuableRepository contribuableRepository;
    private final NotificationRepository notificationRepository;
    private final PaiementRepository paiementRepository;

    public ControleAcces(ContribuableRepository contribuableRepository, NotificationRepository notificationRepository,
                         PaiementRepository paiementRepository) {
        this.paiementRepository = paiementRepository;
        this.contribuableRepository = contribuableRepository;
        this.notificationRepository = notificationRepository;
    }

    @Override
    @SuppressWarnings("unchecked")
    public boolean preHandle(HttpServletRequest requete, HttpServletResponse reponse, Object handler) throws Exception {
        Utilisateur u = SessionCourante.utilisateur().orElse(null);
        if (u == null) return true; // routes publiques : SecurityConfig a déjà refusé les autres

        Map<String, String> variables = (Map<String, String>) requete.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        if (variables == null) return true;
        String chemin = requete.getRequestURI();

        if (u.estContribuable()) {
            String nif = variables.get("nif");
            if (nif != null && !nif.equals(u.identifiant())) return refuser(reponse, "Vous ne pouvez consulter que votre propre dossier.");
            String id = variables.get("id");
            if (id != null && chemin.contains("/notifications/")) {
                boolean sienne = notificationRepository.findById(Long.valueOf(id))
                        .map(n -> n.getContribuable().getNif().equals(u.identifiant())).orElse(false);
                if (!sienne) return refuser(reponse, "Cette notification ne vous appartient pas.");
            }
        }

        if (u.estAgent()) {
            // Chèque à confirmer / rejeter : il doit concerner un contribuable du centre de l'agent
            String idPaiement = variables.get("idPaiement");
            if (idPaiement != null && !paiementRepository.findById(Long.valueOf(idPaiement))
                    .map(p -> SessionCourante.dansMonCentre(p.getBordereau().getDeclaration().getContribuable())).orElse(true)) {
                return refuser(reponse, "Ce paiement relève d'un autre centre fiscal.");
            }
            String nif = variables.get("nif");
            if (nif != null) {
                String centre = contribuableRepository.findByNif(nif)
                        .map(c -> c.getCentreFiscal() != null ? c.getCentreFiscal().getCode() : null).orElse(null);
                if (centre != null && !centre.equals(u.centreCode())) {
                    return refuser(reponse, "Ce contribuable relève d'un autre centre fiscal : vous n'y avez pas accès.");
                }
            }
        }
        return true;
    }

    private static boolean refuser(HttpServletResponse reponse, String message) throws Exception {
        reponse.setStatus(HttpServletResponse.SC_FORBIDDEN);
        reponse.setContentType("application/json;charset=UTF-8");
        reponse.getWriter().write("{\"message\":\"" + message.replace("\"", "'") + "\"}");
        return false;
    }
}
