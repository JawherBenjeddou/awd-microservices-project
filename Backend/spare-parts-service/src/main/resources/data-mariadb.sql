-- Amorçage explicite exécuté sur une seule instance. Les lignes présentes sont conservées.
INSERT INTO pieces (reference, nom, categorie, fabricant) VALUES
    ('FLT-001', 'Filtre à huile', 'ENTRETIEN', 'Bosch'),
    ('BAT-001', 'Batterie 60 Ah', 'ELECTRIQUE', 'Varta'),
    ('RET-001', 'Rétroviseur gauche', 'CARROSSERIE', 'Valeo'),
    ('PLQ-001', 'Plaquettes de frein avant', 'FREINAGE', 'Brembo')
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO compatibilites (piece_id, marque, modele, annee_debut, annee_fin)
    SELECT p.id, 'Renault', 'Clio', 2015, 2022 FROM pieces p WHERE p.reference = 'FLT-001'
      AND NOT EXISTS (SELECT 1 FROM compatibilites c WHERE c.piece_id = p.id
          AND c.marque = 'Renault' AND c.modele = 'Clio' AND c.annee_debut = 2015 AND c.annee_fin = 2022);
INSERT INTO compatibilites (piece_id, marque, modele, annee_debut, annee_fin)
    SELECT p.id, 'Peugeot', '208', 2019, 2024 FROM pieces p WHERE p.reference = 'BAT-001'
      AND NOT EXISTS (SELECT 1 FROM compatibilites c WHERE c.piece_id = p.id
          AND c.marque = 'Peugeot' AND c.modele = '208' AND c.annee_debut = 2019 AND c.annee_fin = 2024);
INSERT INTO compatibilites (piece_id, marque, modele, annee_debut, annee_fin)
    SELECT p.id, 'Renault', 'Clio', 2019, 2024 FROM pieces p WHERE p.reference = 'RET-001'
      AND NOT EXISTS (SELECT 1 FROM compatibilites c WHERE c.piece_id = p.id
          AND c.marque = 'Renault' AND c.modele = 'Clio' AND c.annee_debut = 2019 AND c.annee_fin = 2024);
INSERT INTO compatibilites (piece_id, marque, modele, annee_debut, annee_fin)
    SELECT p.id, 'Volkswagen', 'Polo', 2017, 2023 FROM pieces p WHERE p.reference = 'PLQ-001'
      AND NOT EXISTS (SELECT 1 FROM compatibilites c WHERE c.piece_id = p.id
          AND c.marque = 'Volkswagen' AND c.modele = 'Polo' AND c.annee_debut = 2017 AND c.annee_fin = 2023);

INSERT INTO offres_pieces (piece_id, vendeur_id, etat, prix, stock)
    SELECT p.id, 101, 'NEUVE', 24.90, 12 FROM pieces p WHERE p.reference = 'FLT-001'
      AND NOT EXISTS (SELECT 1 FROM offres_pieces o WHERE o.piece_id = p.id AND o.vendeur_id = 101);
INSERT INTO offres_pieces (piece_id, vendeur_id, etat, prix, stock)
    SELECT p.id, 102, 'NEUVE', 285.00, 4 FROM pieces p WHERE p.reference = 'BAT-001'
      AND NOT EXISTS (SELECT 1 FROM offres_pieces o WHERE o.piece_id = p.id AND o.vendeur_id = 102);
INSERT INTO offres_pieces (piece_id, vendeur_id, etat, prix, stock)
    SELECT p.id, 103, 'OCCASION', 115.00, 2 FROM pieces p WHERE p.reference = 'RET-001'
      AND NOT EXISTS (SELECT 1 FROM offres_pieces o WHERE o.piece_id = p.id AND o.vendeur_id = 103);
INSERT INTO offres_pieces (piece_id, vendeur_id, etat, prix, stock)
    SELECT p.id, 101, 'NEUVE', 89.90, 8 FROM pieces p WHERE p.reference = 'PLQ-001'
      AND NOT EXISTS (SELECT 1 FROM offres_pieces o WHERE o.piece_id = p.id AND o.vendeur_id = 101);
