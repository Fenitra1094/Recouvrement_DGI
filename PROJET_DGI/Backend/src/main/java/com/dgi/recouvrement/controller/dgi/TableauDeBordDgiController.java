package com.dgi.recouvrement.controller.dgi;

import com.dgi.recouvrement.dto.dgi.TableauDeBordDgiDTO;
import com.dgi.recouvrement.service.dgi.TableauDeBordDgiService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/dgi/tableau-de-bord")
@CrossOrigin(origins = "*")
public class TableauDeBordDgiController {

    private final TableauDeBordDgiService service;

    public TableauDeBordDgiController(TableauDeBordDgiService service) {
        this.service = service;
    }

    /**
     * @param matricule agent connecté (son centre par défaut)
     * @param centre    code d'un centre, ou TOUS ; vide = centre de l'agent
     * @param annee     exercice ; vide = toutes les années
     * @param impot     IS, IR, TVA, IRSA ; vide = tous
     */
    @GetMapping
    public ResponseEntity<TableauDeBordDgiDTO> tableauDeBord(@RequestParam(required = false) String matricule,
                                                             @RequestParam(required = false) String centre,
                                                             @RequestParam(required = false) Integer annee,
                                                             @RequestParam(required = false) String impot) {
        return ResponseEntity.ok(service.calculer(matricule, centre, annee, impot));
    }
}
