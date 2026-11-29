package com.dgi.recouvrement.securite;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

/** Accès à l'utilisateur connecté (lu dans le jeton) depuis les services. */
public final class SessionCourante {

    private SessionCourante() {}

    public static Optional<Utilisateur> utilisateur() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        return a != null && a.getPrincipal() instanceof Utilisateur u ? Optional.of(u) : Optional.empty();
    }

    /**
     * Matricule de l'agent connecté : c'est lui qui compte, pas celui envoyé par l'écran
     * (un agent ne peut pas agir au nom d'un autre). Sans connexion agent, on garde la valeur reçue.
     */
    public static String matriculeAgent(String recu) {
        return utilisateur().filter(Utilisateur::estAgent).map(Utilisateur::identifiant).orElse(recu);
    }

    /** Le contribuable relève-t-il du centre de l'agent connecté ? (vrai hors connexion agent) */
    public static boolean dansMonCentre(com.dgi.recouvrement.entity.Contribuable c) {
        String centre = centreAgent();
        return centre == null || (c != null && c.getCentreFiscal() != null && centre.equals(c.getCentreFiscal().getCode()));
    }

    /** Centre de l'agent connecté (null si contribuable ou non connecté). */
    public static String centreAgent() {
        return utilisateur().filter(Utilisateur::estAgent).map(Utilisateur::centreCode).orElse(null);
    }
}
