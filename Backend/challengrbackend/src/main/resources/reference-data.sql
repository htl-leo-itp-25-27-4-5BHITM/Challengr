-- Stammdaten: Kategorien, Challenges, Ränge, Shop.
-- Dev/Test: von Hibernate beim Start geladen. Prod: von ReferenceDataSeeder, nur wenn die Tabellen leer sind.

-- Kategorien (NEU: ohne Suchen, dafür iPhone & Customer)
INSERT INTO challenge_categories (name, description) VALUES
                                                         ('Fitness',  'Beweise deine Kraft und bleib in Bewegung!'),
                                                         ('Wissen',   'Teste dein Wissen über die Welt!'),
                                                         ('Mutprobe', 'Zeig Mut – verlasse deine Komfortzone!'),
                                                         ('iPhone',   'Nutze dein iPhone für kreative Challenges!'),
                                                         ('Customer', 'Von der Community erstellte Challenges.');

---------------------------------------------------------
-- FITNESS (klar messbar, kein Unentschieden)
---------------------------------------------------------
INSERT INTO challenges (text, category_id) VALUES
                                               ('Wer schafft in 60 Sekunden mehr Burpees?',
                                                (SELECT id FROM challenge_categories WHERE name = 'Fitness')),
                                               ('Wer hält länger einen Plank (Unterarmstütz)?',
                                                (SELECT id FROM challenge_categories WHERE name = 'Fitness')),
                                               ('Wer braucht weniger Zeit für 30 Kniebeugen?',
                                                (SELECT id FROM challenge_categories WHERE name = 'Fitness')),
                                               ('Wer springt in 30 Sekunden öfter Seil (auch unsichtbar)?',
                                                (SELECT id FROM challenge_categories WHERE name = 'Fitness')),
                                               ('Wer schafft mehr Liegestütze am Stück ohne Pause?',
                                                (SELECT id FROM challenge_categories WHERE name = 'Fitness'));

---------------------------------------------------------
-- MUTPROBE (klar: gemacht oder nicht)
---------------------------------------------------------
INSERT INTO challenges (text, category_id) VALUES
                                               ('Wer traut sich, eine fremde Person nach einem High-Five zu fragen?',
                                                (SELECT id FROM challenge_categories WHERE name = 'Mutprobe')),
                                               ('Wer traut sich, 10 Sekunden laut ein Lied in der Öffentlichkeit zu singen?',
                                                (SELECT id FROM challenge_categories WHERE name = 'Mutprobe')),
                                               ('Wer traut sich, 30 Sekunden in Superheld-Pose stehen zu bleiben?',
                                                (SELECT id FROM challenge_categories WHERE name = 'Mutprobe')),
                                               ('Wer traut sich, eine peinliche Story aus der Schulzeit zu erzählen?',
                                                (SELECT id FROM challenge_categories WHERE name = 'Mutprobe')),
                                               ('Wer traut sich, 1 Minute lang nur in Reimen zu sprechen?',
                                                (SELECT id FROM challenge_categories WHERE name = 'Mutprobe'));

---------------------------------------------------------
-- iPHONE (klar sichtbares Ergebnis)
---------------------------------------------------------
-- Zusätzliche iPhone-Challenges mit Sensorspielereien
INSERT INTO challenges (text, category_id) VALUES
                                               (
                                                   'Sprint-Challenge: Laufe in 15 Sekunden so weit wie möglich.',
                                                   (SELECT id FROM challenge_categories WHERE name = 'iPhone')
                                               ),
                                               (
                                                   'Check-In-Spot: Erreiche den Zielpunkt auf der Karte.',
                                                   (SELECT id FROM challenge_categories WHERE name = 'iPhone')
                                               ),
                                               (
                                                   'Kompass-Präzision: Richte dich auf einen zufälligen Zielwinkel aus.',
                                                   (SELECT id FROM challenge_categories WHERE name = 'iPhone')
                                               ),
                                               (
                                                   'Shake-Challenge: Schüttle das iPhone 5 Sekunden lang maximal.',
                                                   (SELECT id FROM challenge_categories WHERE name = 'iPhone')
                                               ),
                                               (
                                                   'Schrei-Challenge: Sei in 10 Sekunden so laut wie möglich.',
                                                   (SELECT id FROM challenge_categories WHERE name = 'iPhone')
                                               ),
                                               (
                                                   'Foto-Beweis: Finde ein rotes Auto und fotografiere es.',
                                                   (SELECT id FROM challenge_categories WHERE name = 'iPhone')
                                               ),
                                               (
                                                   'Liegestütz-Zähler: Zähle deine Push-Ups mit der Nase auf dem Screen.',
                                                   (SELECT id FROM challenge_categories WHERE name = 'iPhone')
                                               );

---------------------------------------------------------
-- RANKS (unverändert)
---------------------------------------------------------
INSERT INTO rank (name, min, max, color) VALUES
                                             ('Quitter', 0, 99, 'gray'),
                                             ('Punchbag', 100, 199, 'red'),
                                             ('Scrapper', 200, 349, 'green'),
                                             ('Contender', 350, 599, 'yellow'),
                                             ('Tryhard', 600, 949, 'orange'),
                                             ('Brawler', 950, 1399, 'red'),
                                             ('Dueler', 1400, 1999, 'purple'),
                                             ('Challengr', 2000, 2800, 'yellow');

---------------------------------------------------------
-- SHOP ITEMS
---------------------------------------------------------
INSERT INTO shop_item (code, name, imageName, price, rarity) VALUES
                                             ('coin', 'Coin', 'Coin 1', 50, 'common'),
                                             ('trophy', 'Trophy', 'Trophy 1', 100, 'common'),
                                             ('combo_booster', 'Combo Booster', 'ComboBooster 1', 150, 'uncommon'),
                                             ('trophy_boost', 'Trophy Boost', 'Energieflasche 1', 200, 'uncommon'),
                                             ('rematch_ticket', 'Rematch Ticket', 'RematchTicket 1', 250, 'rare'),
                                             ('stealth_cloak', 'Stealth Cloak', 'StealthCloak 1', 300, 'rare'),
                                             ('streak_saver', 'Streak Saver', 'StreakSaver 1', 400, 'epic'),
                                             ('point_shield', 'Point Shield', 'PunkteSchild 1', 600, 'epic'),
                                             ('full_stealth_potion', 'Full Stealth Potion', 'Unsichtbar 1', 800, 'legendary');


