-- ==========================================================
-- Migration : journal des changements du dossier fiscal
--  - nouvelle table de référence types_operation (avec "automatique")
--  - affectations_contribuables : Id_types_operation remplace type_operation + origine,
--    reference_dossier (n° du dossier papier archivé au centre) remplace pieces_justificatives
-- Peut être rejoué sans risque (IF EXISTS / ON CONFLICT).
-- Lancement : docker exec -i ssif-db psql -U dgi_user -d recouvrement_db < database/migration_types_operation.sql
-- ==========================================================

CREATE TABLE IF NOT EXISTS types_operation (
    id_types_operation SERIAL PRIMARY KEY,
    code               VARCHAR(40)  NOT NULL UNIQUE,
    libelle            VARCHAR(100) NOT NULL,
    automatique        BOOLEAN      NOT NULL
);

INSERT INTO types_operation (code, libelle, automatique) VALUES
('PASSAGE_AUTOMATIQUE_IS_IR',  'Passage automatique au régime du réel',      TRUE),
('PASSAGE_AUTOMATIQUE_CENTRE', 'Passage automatique à un centre supérieur',  TRUE),
('CHANGEMENT_REGIME',          'Changement de régime',                       FALSE),
('CHANGEMENT_CENTRE',          'Changement de centre fiscal',                FALSE),
('AJOUT_IMPOT',                'Ajout d''un impôt',                          FALSE),
('FIN_IMPOT',                  'Fin d''un impôt',                            FALSE),
('CESSATION',                  'Cessation d''activité',                      FALSE),
('REPRISE_ACTIVITE',           'Reprise d''activité',                        FALSE)
ON CONFLICT (code) DO UPDATE SET libelle = EXCLUDED.libelle, automatique = EXCLUDED.automatique;

ALTER TABLE affectations_contribuables ADD COLUMN IF NOT EXISTS id_types_operation INT REFERENCES types_operation(id_types_operation);
ALTER TABLE affectations_contribuables ADD COLUMN IF NOT EXISTS reference_dossier VARCHAR(100);

-- Reprise des lignes existantes (ancienne colonne texte), puis suppression des anciennes colonnes
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_name = 'affectations_contribuables' AND column_name = 'type_operation') THEN
        EXECUTE 'UPDATE affectations_contribuables a SET id_types_operation = t.id_types_operation
                 FROM types_operation t WHERE t.code = a.type_operation AND a.id_types_operation IS NULL';
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_name = 'affectations_contribuables' AND column_name = 'pieces_justificatives') THEN
        EXECUTE 'UPDATE affectations_contribuables SET reference_dossier = pieces_justificatives
                 WHERE reference_dossier IS NULL';
    END IF;
END $$;

ALTER TABLE affectations_contribuables ALTER COLUMN id_types_operation SET NOT NULL;
ALTER TABLE affectations_contribuables DROP COLUMN IF EXISTS type_operation;
ALTER TABLE affectations_contribuables DROP COLUMN IF EXISTS origine;
ALTER TABLE affectations_contribuables DROP COLUMN IF EXISTS pieces_justificatives;
