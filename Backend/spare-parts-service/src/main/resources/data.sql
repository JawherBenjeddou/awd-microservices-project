INSERT INTO pieces (reference, nom, categorie, fabricant) VALUES
    ('FLT-001', 'Filtre à huile', 'ENTRETIEN', 'Bosch'),
    ('BAT-001', 'Batterie 60 Ah', 'ELECTRIQUE', 'Varta'),
    ('RET-001', 'Rétroviseur gauche', 'CARROSSERIE', 'Valeo'),
    ('PLQ-001', 'Plaquettes de frein avant', 'FREINAGE', 'Brembo');

INSERT INTO compatibilites (piece_id, marque, modele, annee_debut, annee_fin)
    SELECT id, 'Renault', 'Clio', 2015, 2022 FROM pieces WHERE reference = 'FLT-001';
INSERT INTO compatibilites (piece_id, marque, modele, annee_debut, annee_fin)
    SELECT id, 'Peugeot', '208', 2019, 2024 FROM pieces WHERE reference = 'BAT-001';
INSERT INTO compatibilites (piece_id, marque, modele, annee_debut, annee_fin)
    SELECT id, 'Renault', 'Clio', 2019, 2024 FROM pieces WHERE reference = 'RET-001';
INSERT INTO compatibilites (piece_id, marque, modele, annee_debut, annee_fin)
    SELECT id, 'Volkswagen', 'Polo', 2017, 2023 FROM pieces WHERE reference = 'PLQ-001';

INSERT INTO offres_pieces (piece_id, vendeur_id, etat, prix, stock)
    SELECT id, 101, 'NEUVE', 24.90, 12 FROM pieces WHERE reference = 'FLT-001';
INSERT INTO offres_pieces (piece_id, vendeur_id, etat, prix, stock)
    SELECT id, 102, 'NEUVE', 285.00, 4 FROM pieces WHERE reference = 'BAT-001';
INSERT INTO offres_pieces (piece_id, vendeur_id, etat, prix, stock)
    SELECT id, 103, 'OCCASION', 115.00, 2 FROM pieces WHERE reference = 'RET-001';
INSERT INTO offres_pieces (piece_id, vendeur_id, etat, prix, stock)
    SELECT id, 101, 'NEUVE', 89.90, 8 FROM pieces WHERE reference = 'PLQ-001';
