package com.dgi.recouvrement.securite;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Optional;

/**
 * Création et vérification des jetons de connexion (JWT signés HMAC-SHA256).
 * Le jeton porte l'identité, le rôle et le centre ; il expire après une durée fixe
 * (plus courte pour un contribuable que pour un agent).
 */
@Service
public class JwtService {

    private final SecretKey cle;
    private final long dureeAgentMs;
    private final long dureeContribuableMs;

    public JwtService(@Value("${app.jwt.secret}") String secret,
                      @Value("${app.jwt.expiration-ms}") long dureeAgentMs,
                      @Value("${app.jwt.expiration-contribuable-ms}") long dureeContribuableMs) {
        this.cle = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.dureeAgentMs = dureeAgentMs;
        this.dureeContribuableMs = dureeContribuableMs;
    }

    public Jeton creer(Utilisateur u) {
        long duree = u.estContribuable() ? dureeContribuableMs : dureeAgentMs;
        Date maintenant = new Date();
        Date expiration = new Date(maintenant.getTime() + duree);
        String jeton = Jwts.builder()
                .subject(u.identifiant())
                .claim("type", u.type())
                .claim("role", u.role())
                .claim("centre", u.centreCode())
                .issuedAt(maintenant)
                .expiration(expiration)
                .signWith(cle)
                .compact();
        return new Jeton(jeton, expiration.getTime());
    }

    /** Jeton valide (signature et date) -> utilisateur ; sinon vide. */
    public Optional<Utilisateur> lire(String jeton) {
        try {
            Claims c = Jwts.parser().verifyWith(cle).build().parseSignedClaims(jeton).getPayload();
            return Optional.of(new Utilisateur(c.get("type", String.class), c.getSubject(),
                    c.get("role", String.class), c.get("centre", String.class)));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public record Jeton(String valeur, long expireLe) {}
}
