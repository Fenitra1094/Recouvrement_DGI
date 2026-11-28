package com.dgi.recouvrement.controller.dgi;

import com.dgi.recouvrement.dto.dgi.DossierFiscalDTO;
import com.dgi.recouvrement.dto.dgi.DossierFiscalDTO.MouvementDTO;
import com.dgi.recouvrement.dto.dgi.OperationDossierRequest;
import com.dgi.recouvrement.service.dgi.DossierFiscalService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Régime et assujettissements d'un contribuable. Pas de demande en ligne : le chef de centre enregistre
 * le changement après avoir reçu le contribuable et examiné ses pièces ; chaque changement est tracé à son nom.
 */
@RestController
@RequestMapping("/api/dgi/dossiers")
@CrossOrigin(origins = "*")
public class DossierFiscalController {

    private final DossierFiscalService service;

    public DossierFiscalController(DossierFiscalService service) {
        this.service = service;
    }

    @GetMapping("/{nif}")
    public ResponseEntity<DossierFiscalDTO> dossier(@PathVariable String nif) {
        return ResponseEntity.ok(service.dossier(nif));
    }

    /** Journal de tous les changements (automatiques et par les chefs de centre). */
    @GetMapping("/journal")
    public ResponseEntity<List<MouvementDTO>> journal() {
        return ResponseEntity.ok(service.journal());
    }

    @PostMapping("/{nif}/changement-regime")
    public ResponseEntity<DossierFiscalDTO> changerRegime(@PathVariable String nif, @RequestBody OperationDossierRequest r) {
        return ResponseEntity.ok(service.changerRegime(nif, r));
    }

    @PostMapping("/{nif}/changement-centre")
    public ResponseEntity<DossierFiscalDTO> changerCentre(@PathVariable String nif, @RequestBody OperationDossierRequest r) {
        return ResponseEntity.ok(service.changerCentre(nif, r));
    }

    @PostMapping("/{nif}/ajout-impot")
    public ResponseEntity<DossierFiscalDTO> ajouterImpot(@PathVariable String nif, @RequestBody OperationDossierRequest r) {
        return ResponseEntity.ok(service.ajouterImpot(nif, r));
    }

    @PostMapping("/{nif}/fin-impot")
    public ResponseEntity<DossierFiscalDTO> terminerImpot(@PathVariable String nif, @RequestBody OperationDossierRequest r) {
        return ResponseEntity.ok(service.terminerImpot(nif, r));
    }

    @PostMapping("/{nif}/cessation")
    public ResponseEntity<DossierFiscalDTO> cessation(@PathVariable String nif, @RequestBody OperationDossierRequest r) {
        return ResponseEntity.ok(service.cesserActivite(nif, r));
    }

    @PostMapping("/{nif}/reprise")
    public ResponseEntity<DossierFiscalDTO> reprise(@PathVariable String nif, @RequestBody OperationDossierRequest r) {
        return ResponseEntity.ok(service.reprendreActivite(nif, r));
    }
}
