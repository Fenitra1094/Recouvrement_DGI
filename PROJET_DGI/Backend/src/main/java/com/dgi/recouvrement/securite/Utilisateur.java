package com.dgi.recouvrement.securite;

/**
 * Utilisateur connecté, lu dans le jeton JWT (jamais dans ce que l'écran envoie).
 * @param type        CONTRIBUABLE ou AGENT
 * @param identifiant NIF du contribuable, ou matricule de l'agent
 * @param role        CONTRIBUABLE, AGENT ou CHEF_CENTRE
 * @param centreCode  centre fiscal de l'agent (vide pour un contribuable)
 */
public record Utilisateur(String type, String identifiant, String role, String centreCode) {

    public static final String CONTRIBUABLE = "CONTRIBUABLE";
    public static final String AGENT = "AGENT";

    public boolean estContribuable() { return CONTRIBUABLE.equals(type); }
    public boolean estAgent() { return AGENT.equals(type); }
    public boolean estChefDeCentre() { return "CHEF_CENTRE".equals(role); }
}
