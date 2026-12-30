-- Catalogue de démonstration de la plateforme Docker Compose (PostgreSQL), exécuté à chaque
-- démarrage. Une ligne déjà présente est conservée telle quelle, y compris son stock.
-- Les quatre premières pièces sont celles de data.sql ; les suivantes couvrent les véhicules des
-- annonces de démonstration de MS1. Une compatibilité « * » désigne un consommable universel.
drop table if exists catalogue;

insert into pieces (id, reference, nom, categorie, fabricant) values
    (1, 'FLT-001', 'Filtre à huile', 'ENTRETIEN', 'Bosch'),
    (2, 'BAT-001', 'Batterie 60 Ah', 'ELECTRIQUE', 'Varta'),
    (3, 'RET-001', 'Rétroviseur gauche', 'CARROSSERIE', 'Valeo'),
    (4, 'PLQ-001', 'Plaquettes de frein avant', 'FREINAGE', 'Brembo'),
    (5, 'HUI-001', 'Huile moteur 5W-30 (bidon 5 L)', 'ENTRETIEN', 'Motul'),
    (6, 'FLT-002', 'Filtre à huile sport', 'ENTRETIEN', 'Mann-Filter'),
    (7, 'PLQ-002', 'Plaquettes de frein sport avant', 'FREINAGE', 'Brembo'),
    (8, 'AMO-001', 'Amortisseur avant', 'SUSPENSION', 'Bilstein'),
    (9, 'BOU-001', 'Bougies d''allumage (jeu de 6)', 'MOTEUR', 'NGK'),
    (10, 'ESS-001', 'Balais d''essuie-glace', 'CARROSSERIE', 'Bosch')
on conflict do nothing;

insert into compatibilites (id, piece_id, marque, modele, annee_debut, annee_fin) values
    (1, 1, 'Renault', 'Clio', 2015, 2022),
    (2, 2, 'Peugeot', '208', 2019, 2024),
    (3, 3, 'Renault', 'Clio', 2019, 2024),
    (4, 4, 'Volkswagen', 'Polo', 2017, 2023),
    (5, 5, '*', '*', 1990, 2035),
    (6, 6, 'BMW', 'M3', 2014, 2020),
    (7, 6, 'Audi', 'RS 6 Avant', 2019, 2025),
    (8, 6, 'Porsche', 'Panamera Turbo', 2017, 2024),
    (9, 7, 'BMW', 'M3', 2014, 2020),
    (10, 7, 'Audi', 'RS 6 Avant', 2019, 2025),
    (11, 8, 'Audi', 'RS 6 Avant', 2019, 2025),
    (12, 8, 'BMW', '*', 2012, 2022),
    (13, 9, 'BMW', 'M3', 2014, 2020),
    (14, 9, 'Porsche', 'Panamera Turbo', 2017, 2024),
    (15, 10, '*', '*', 1990, 2035)
on conflict do nothing;

-- Le vendeur 1 est le profil professionnel du compte de démonstration « admin ».
insert into offres_pieces (id, piece_id, vendeur_id, etat, prix, stock) values
    (1, 1, 101, 'NEUVE', 24.90, 12),
    (2, 2, 102, 'NEUVE', 285.00, 4),
    (3, 3, 103, 'OCCASION', 115.00, 2),
    (4, 4, 101, 'NEUVE', 89.90, 8),
    (5, 5, 1, 'NEUVE', 68.00, 40),
    (6, 6, 1, 'NEUVE', 42.50, 15),
    (7, 6, 101, 'RECONDITIONNEE', 29.00, 3),
    (8, 7, 1, 'NEUVE', 320.00, 6),
    (9, 8, 1, 'NEUVE', 540.00, 4),
    (10, 8, 103, 'OCCASION', 260.00, 1),
    (11, 9, 1, 'NEUVE', 96.00, 10),
    (12, 10, 1, 'NEUVE', 35.00, 25)
on conflict do nothing;

-- Les identifiants ci-dessus sont explicites : les prochaines lignes créées par l'application
-- continuent après eux.
select setval(pg_get_serial_sequence('pieces', 'id'), (select max(id) from pieces));
select setval(pg_get_serial_sequence('compatibilites', 'id'), (select max(id) from compatibilites));
select setval(pg_get_serial_sequence('offres_pieces', 'id'), (select max(id) from offres_pieces));
