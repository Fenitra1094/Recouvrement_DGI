package com.dgi.recouvrement.controller.contribuable;

import com.dgi.recouvrement.dto.contribuable.AideParametresDTO;
import com.dgi.recouvrement.dto.contribuable.ChangementMotDePasseRequest;
import com.dgi.recouvrement.dto.contribuable.ProfilDTO;
import com.dgi.recouvrement.dto.contribuable.StatistiquesDTO;
import com.dgi.recouvrement.service.contribuable.ProfilService;
import com.dgi.recouvrement.service.contribuable.StatistiquesService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** Pages Statistiques, Mon profil et Aide de l'espace contribuable. */
@RestController
@RequestMapping("/api/contribuable")
@CrossOrigin(origins = "*")
public class ProfilStatistiquesController {

    private final StatistiquesService statistiquesService;
    private final ProfilService profilService;

    public ProfilStatistiquesController(StatistiquesService statistiquesService, ProfilService profilService) {
        this.statistiquesService = statistiquesService;
        this.profilService = profilService;
    }

    @GetMapping("/statistiques/{nif}")
    public ResponseEntity<StatistiquesDTO> statistiques(@PathVariable String nif,
                                                        @RequestParam(required = false) Integer annee) {
        return ResponseEntity.ok(statistiquesService.getStatistiques(nif, annee));
    }

    @GetMapping("/profil/{nif}")
    public ResponseEntity<ProfilDTO> profil(@PathVariable String nif) {
        return ResponseEntity.ok(profilService.getProfil(nif));
    }

    @PutMapping("/profil/{nif}/mot-de-passe")
    public ResponseEntity<Void> changerMotDePasse(@PathVariable String nif, @RequestBody ChangementMotDePasseRequest req) {
        profilService.changerMotDePasse(nif, req);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/aide/parametres")
    public ResponseEntity<AideParametresDTO> parametresAide() {
        return ResponseEntity.ok(profilService.getParametresAide());
    }
}
