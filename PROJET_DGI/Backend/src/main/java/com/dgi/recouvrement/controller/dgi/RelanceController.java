package com.dgi.recouvrement.controller.dgi;

import com.dgi.recouvrement.dto.dgi.JournalRelancesDTO;
import com.dgi.recouvrement.dto.dgi.MiseEnDemeureDTO;
import com.dgi.recouvrement.dto.dgi.ResultatCampagneDTO;
import com.dgi.recouvrement.service.dgi.MiseEnDemeureService;
import com.dgi.recouvrement.service.dgi.RelanceService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/dgi/relances")
@CrossOrigin(origins = "*")
public class RelanceController {

    private final RelanceService relanceService;
    private final MiseEnDemeureService miseEnDemeureService;

    public RelanceController(RelanceService relanceService, MiseEnDemeureService miseEnDemeureService) {
        this.relanceService = relanceService;
        this.miseEnDemeureService = miseEnDemeureService;
    }

    @GetMapping
    public ResponseEntity<JournalRelancesDTO> getJournal() {
        return ResponseEntity.ok(relanceService.getJournal());
    }

    /** Lance la relance immédiatement (démonstration, ou rattrapage sans attendre la planification). */
    @PostMapping("/lancer")
    public ResponseEntity<ResultatCampagneDTO> lancer() {
        return ResponseEntity.ok(relanceService.lancerCampagne("MANUEL"));
    }

    /** Mises en demeure envoyées et état des obligations visées (en délai, à poursuivre, régularisées). */
    @GetMapping("/mises-en-demeure")
    public ResponseEntity<List<MiseEnDemeureDTO>> misesEnDemeure() {
        return ResponseEntity.ok(miseEnDemeureService.lister());
    }
}
