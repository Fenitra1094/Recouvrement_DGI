package com.dgi.recouvrement.controller.dgi;

import com.dgi.recouvrement.dto.dgi.ContribuableDgiDTO.FicheDTO;
import com.dgi.recouvrement.dto.dgi.ContribuableDgiDTO.LigneDTO;
import com.dgi.recouvrement.service.dgi.ContribuableDgiService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Liste des contribuables (filtrée côté écran) et fiche complète d'un contribuable. */
@RestController
@RequestMapping("/api/dgi/contribuables")
@CrossOrigin(origins = "*")
public class ContribuableDgiController {

    private final ContribuableDgiService service;

    public ContribuableDgiController(ContribuableDgiService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<List<LigneDTO>> liste() {
        return ResponseEntity.ok(service.liste());
    }

    @GetMapping("/{nif}/fiche")
    public ResponseEntity<FicheDTO> fiche(@PathVariable String nif) {
        return ResponseEntity.ok(service.fiche(nif));
    }
}
