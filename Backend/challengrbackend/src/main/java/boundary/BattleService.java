package boundary;

import control.*;
import entity.*;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.LockModeType;
import jakarta.transaction.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

@ApplicationScoped
public class BattleService {

    @Inject
    control.BountyService bountyService;

    @Inject
    control.ChaosService chaos;

    @Inject
    control.AppClients appClients;

    @Inject
    control.CharacterLevel characterLevel;

    @Inject
    BattleRepository battleRepository;

    @Inject
    control.BlockRepository blockRepository;

    @Inject
    control.FriendshipRepository friendships;

    @Inject
    PlayerRepository playerRepository;

    @Inject
    ChallengeRepository challengeRepository;

    @Inject
    ChallengeCategoriesRepository categoryRepository;

    @Inject
    RankRepository rankRepository;

    @Inject
    QuizHistory quizHistory;

    @Inject
    PracticeBot practiceBot;

    @Transactional
    public Battle findById(Long battleId) {
        return battleRepository.findById(battleId);
    }

    @Transactional
    public void updatePlayer(Player player) {
        playerRepository.save(player);
    }

    /** "Konflikte in Folge" zurücksetzen – lädt die Spieler frisch (kein Überschreiben mit altem Stand). */
    @Transactional
    public void resetConflicts(String... playerIds) {
        for (String id : playerIds) {
            Player p = playerRepository.findById(id);
            if (p != null) p.setConsecutiveConflicts(0);
        }
    }

    /**
     * Konflikt (beide stimmen für sich selbst) zählen. Ab dem 3. in Folge gibt es Abzug:
     * 3 → 10, 4 → 20 … Punkte. Lädt den Spieler frisch.
     * @return Abzug in Punkten
     */
    @Transactional
    public int applyConflict(String playerId) {
        Player player = playerRepository.lockFresh(playerId);
        if (player == null) return 0;
        int current = player.getConsecutiveConflicts() + 1;
        player.setConsecutiveConflicts(current);
        int penalty = current >= 3 ? (current - 2) * 10 : 0;
        if (penalty > 0) {
            player.setPoints(Math.max(0, player.getPoints() - penalty));
        }
        System.out.printf("Konflikt für %s: %d in Folge, Abzug %d%n", player.getName(), current, penalty);
        return penalty;
    }

    // Neues Battle anlegen (ohne Modus = Friendly, z.B. alte Apps)
    @Transactional
    public Battle createRequestedBattle(String fromPlayerId,
                                        String toPlayerId,
                                        Long challengeId) {
        return createRequestedBattle(fromPlayerId, toPlayerId, challengeId, BattleMode.FRIENDLY);
    }

    /**
     * Neues Battle anlegen.
     * Liga: der Server wählt die Challenge zufällig (Wissen-Frage bzw. vom Handy gemessene Challenge),
     * damit sich niemand seine Lieblings-Challenge aussucht. Friendly: challengeId vom Herausforderer.
     */
    @Transactional
    public Battle createRequestedBattle(String fromPlayerId,
                                        String toPlayerId,
                                        Long challengeId,
                                        BattleMode mode) {

        if (fromPlayerId == null || toPlayerId == null) {
            throw new BattleRejectedException("Spieler fehlt");
        }
        if (fromPlayerId.equals(toPlayerId)) {
            throw new BattleRejectedException("Du kannst dich nicht selbst herausfordern");
        }
        boolean practice = PracticeBot.is(toPlayerId);
        if (PracticeBot.is(fromPlayerId)) {
            throw new BattleRejectedException("Ungültiger Absender");
        }
        if (practice) {
            if (!mode.isRanked()) {
                throw new BattleRejectedException("Üben geht als Quiz-Show oder Real-Life-Challenge");
            }
            practiceBot.ensure();
        }
        // B2: blockiert (egal von wem) → keine Herausforderung möglich
        if (blockRepository.blockedEitherWay(fromPlayerId, toPlayerId)) {
            throw new BattleRejectedException("Dieser Spieler ist nicht erreichbar");
        }
        if (battleRepository.existsOpenRequestBetween(fromPlayerId, toPlayerId,
                LocalDateTime.now().minus(REQUEST_TIMEOUT))) {
            throw new BattleRejectedException("Mit diesem Spieler läuft schon eine offene Challenge");
        }
        // Wer mitten im Battle steckt, kann keine neue Anfrage bekommen oder schicken
        // (der Bot spielt mit allen gleichzeitig)
        if (!practice && isInRunningBattle(toPlayerId)) {
            throw new BattleRejectedException("Spieler ist gerade in einem Battle");
        }
        if (isInRunningBattle(fromPlayerId)) {
            throw new BattleRejectedException("Du bist gerade in einem Battle");
        }

        Player from = playerRepository.findById(fromPlayerId);
        if (from == null) {
            throw new IllegalArgumentException("fromPlayer not found");
        }

        Player to = playerRepository.findById(toPlayerId);
        if (to == null) {
            throw new IllegalArgumentException("toPlayer not found");
        }

        boolean stranger = !practice && !friendships.areFriends(fromPlayerId, toPlayerId);
        if (stranger) checkStrangerRules(from, to);

        Challenges challenge = pickChallenge(mode, challengeId, fromPlayerId, toPlayerId);
        if (stranger && ChallengeRepository.isFriendsOnly(challenge)) {
            throw new BattleRejectedException("Diese Challenge ist gerade nicht verfügbar");
        }

        ChallengeCategory category = challenge.getChallengeCategory();

        Battle battle = new Battle();
        battle.setFromPlayer(from);
        battle.setToPlayer(to);
        battle.setChallenge(challenge);
        battle.setCategory(category);
        battle.setStatus("REQUESTED");
        battle.setType(mode.name());

        // ⬇️ Zielpunkt für iPhone-Check-In-Spot-Challenge setzen
        if ("iPhone".equalsIgnoreCase(category.getName())
                && challenge.getText() != null
                && challenge.getText().contains("Check-In-Spot")) {

            Double playerLat = from.getLatitude();
            Double playerLon = from.getLongitude();

            if (playerLat != null && playerLon != null) {
                double radius = 500.0; // 500 m

                double angle = Math.random() * 2 * Math.PI;
                double r = radius * Math.sqrt(Math.random());

                double dLat = (r * Math.cos(angle)) / 111_320.0;
                double dLon = (r * Math.sin(angle)) / (111_320.0 * Math.cos(Math.toRadians(playerLat)));

                double targetLat = playerLat + dLat;
                double targetLon = playerLon + dLon;

                battle.setTargetLatitude(targetLat);
                battle.setTargetLongitude(targetLon);
            }
        }

        battleRepository.persist(battle);
        return battle;
    }

    /** So nah muss ein Fremder sein (gerechnet mit seiner gerundeten Position; die Karte zeigt höchstens 300 m). */
    static final double STRANGER_MAX_DISTANCE_METERS = 400;
    /** So viele Anfragen an Fremde darf ein Spieler pro Stunde schicken. */
    static final int STRANGER_REQUESTS_PER_HOUR = 20;
    /** So lange darf man einen Fremden nach seiner Ablehnung nicht wieder herausfordern. */
    static final Duration STRANGER_DECLINE_PAUSE = Duration.ofMinutes(10);

    /**
     * Schutz vor Fremden (Freunde und Übungs-Bot ausgenommen). Immer derselbe Grund wie bei einer Blockierung:
     * den übersetzen alte Apps schon, und er verrät nicht, woran es liegt.
     * Wer nicht auf der Karte zu sehen ist (unsichtbar, nur für Freunde, inaktiv), fällt auch weg, sonst ließe sich über die Entfernung ihr Standort eingrenzen.
     */
    private void checkStrangerRules(Player from, Player to) {
        LocalDateTime now = LocalDateTime.now();
        List<String> notCounted = new java.util.ArrayList<>(friendships.listFriendIds(from.getId()));
        notCounted.add(PracticeBot.ID);
        boolean allowed = PlayerRessources.isVisibleNow(to, false, java.time.Instant.now())
                && LocationPrivacy.hasPosition(from)
                && LocationPrivacy.coarseDistanceMeters(from.getLatitude(), from.getLongitude(), to) <= STRANGER_MAX_DISTANCE_METERS
                && !battleRepository.existsDeclinedSince(from.getId(), to.getId(), now.minus(STRANGER_DECLINE_PAUSE))
                && battleRepository.countRequestsFromSince(from.getId(), now.minusHours(1), notCounted) < STRANGER_REQUESTS_PER_HOUR;
        if (!allowed) throw new BattleRejectedException("Dieser Spieler ist nicht erreichbar");
    }

    /**
     * Status eines laufenden Battles ändern (READY_FOR_VOTING, DONE_SURRENDER, CHECKIN_DONE …).
     * Prüfen und Setzen passieren gesperrt in einem Schritt – sonst könnte ein
     * gleichzeitiger Aufruf ein schon beendetes Battle wieder "aufwecken".
     *
     * @return das Battle, oder null wenn es nicht läuft (noch Anfrage oder schon beendet)
     */
    @Transactional
    public Battle updateRunningStatus(Long battleId, String newStatus) {
        Battle battle = battleRepository.findById(battleId, LockModeType.PESSIMISTIC_WRITE);
        if (battle == null || isFinal(battle.getStatus()) || "REQUESTED".equals(battle.getStatus())) {
            return null;
        }
        battle.setStatus(newStatus);
        battle.getFromPlayer().getId();
        battle.getToPlayer().getId();
        return battle;
    }

    // Status ändern (ohne Prüfung – nur für Tests/Admin)
    @Transactional
    public Battle updateStatus(Long battleId, String newStatus) {
        Battle battle = battleRepository.findById(battleId);
        if (battle == null) {
            throw new IllegalArgumentException("battle not found");
        }
        battle.setStatus(newStatus);
        return battle;
    }

    /** Wie lange eine Anfrage angenommen werden kann, bevor sie abläuft. */
    public static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(60);

    /** Ein angenommenes Battle ohne Fortschritt wird nach dieser Zeit abgebrochen (ohne Punkte). */
    public static final Duration ACTIVE_BATTLE_TIMEOUT = Duration.ofMinutes(10);

    /** Endzustände – danach passiert mit dem Battle nichts mehr. */
    public static final List<String> FINAL_STATUSES =
            List.of("DONE", "EXPIRED", "CANCELLED", "DECLINED", "ABANDONED");

    public static boolean isFinal(String status) {
        return status != null && FINAL_STATUSES.contains(status);
    }

    /**
     * Bricht laufende Battles ab, bei denen seit ACTIVE_BATTLE_TIMEOUT nichts passiert ist
     * (z.B. ein Spieler hat die App geschlossen). Keine Punkte für niemanden.
     */
    @Transactional
    public List<Battle> abandonStaleBattles(LocalDateTime now) {
        List<String> notActive = new java.util.ArrayList<>(FINAL_STATUSES);
        notActive.add("REQUESTED"); // Anfragen laufen über REQUEST_TIMEOUT ab
        List<Battle> stale = battleRepository.findActiveStaleSince(now.minus(ACTIVE_BATTLE_TIMEOUT), notActive);
        for (Battle b : stale) {
            b.setStatus("ABANDONED");
            b.getFromPlayer().getId();
            b.getToPlayer().getId();
        }
        return stale;
    }

    /**
     * Status-Wechsel, der nur aus REQUESTED erlaubt ist (ACCEPTED, DECLINED, CANCELLED).
     * - CANCELLED darf nur der Herausforderer (from) setzen.
     * - ACCEPTED/DECLINED darf nur der Herausgeforderte (to) setzen.
     * - Abgelaufene Anfragen werden dabei auf EXPIRED gesetzt.
     * Gibt das Battle zurück, wenn der Wechsel passiert ist, sonst null.
     */
    @Transactional
    public Battle transitionFromRequested(Long battleId, String newStatus, String byPlayerId) {
        // Mit Sperre und frisch gelesen: Annehmen und Zurückziehen können gleichzeitig kommen, nur eines darf gelten
        Battle battle = battleRepository.findById(battleId, LockModeType.PESSIMISTIC_WRITE);
        if (battle != null) battleRepository.getEntityManager().refresh(battle);
        if (battle == null || !"REQUESTED".equals(battle.getStatus())) {
            return null;
        }

        String fromId = battle.getFromPlayer().getId();
        String toId   = battle.getToPlayer().getId();
        if ("CANCELLED".equals(newStatus)) {
            if (byPlayerId != null && !byPlayerId.equals(fromId)) return null;
        } else if (byPlayerId != null && !byPlayerId.equals(toId)) {
            return null;
        }

        if (isExpired(battle, LocalDateTime.now())) {
            battle.setStatus("EXPIRED");
            return "ACCEPTED".equals(newStatus) ? null : battle;
        }

        battle.setStatus(newStatus);
        return battle;
    }

    /**
     * Ein Battle beginnt: Andere eigene Anfragen der beiden zurückziehen. Sonst nimmt sie jemand an, während der Spieler
     * schon spielt, und er steckt in zwei Battles. Gibt die zurückgezogenen zurück, damit alle davon erfahren.
     */
    @Transactional
    public List<Battle> withdrawOtherRequests(Battle started) {
        List<Battle> withdrawn = new java.util.ArrayList<>();
        for (String playerId : List.of(started.getFromPlayer().getId(), started.getToPlayer().getId())) {
            for (Battle b : findPendingRequestsFrom(playerId, LocalDateTime.now())) {
                if (!b.getId().equals(started.getId()) && transitionFromRequested(b.getId(), "CANCELLED", playerId) != null) withdrawn.add(b);
            }
        }
        return withdrawn;
    }

    /** Beim Blockieren: offene Herausforderungen zwischen den beiden zurückziehen. */
    @Transactional
    public List<Battle> withdrawBetween(String a, String b) {
        List<Battle> withdrawn = new java.util.ArrayList<>();
        for (String from : List.of(a, b)) {
            String to = from.equals(a) ? b : a;
            for (Battle x : findPendingRequestsFrom(from, LocalDateTime.now())) {
                if (x.getToPlayer().getId().equals(to) && transitionFromRequested(x.getId(), "CANCELLED", from) != null) withdrawn.add(x);
            }
        }
        return withdrawn;
    }

    /** Setzt alle zu alten REQUESTED-Battles auf EXPIRED und gibt sie zurück. */
    @Transactional
    public List<Battle> expireStaleRequests(LocalDateTime now) {
        List<Battle> stale = battleRepository.findRequestedOlderThan(now.minus(REQUEST_TIMEOUT));
        for (Battle b : stale) {
            b.setStatus("EXPIRED");
            // Lazy-Felder für den Aufrufer außerhalb der Transaktion laden
            b.getFromPlayer().getId();
            b.getToPlayer().getId();
        }
        return stale;
    }

    /** Offene, noch gültige Anfragen an einen Spieler (z.B. nach Reconnect erneut zustellen). */
    @Transactional
    public List<Battle> findPendingRequestsFor(String toPlayerId, LocalDateTime now) {
        List<Battle> pending = battleRepository.findRequestedForSince(toPlayerId, now.minus(REQUEST_TIMEOUT));
        for (Battle b : pending) {
            b.getChallenge().getText();
            if (b.getChallenge().getChallengeCategory() != null) {
                b.getChallenge().getChallengeCategory().getName();
            }
        }
        return pending;
    }

    /** Offene, noch gültige Anfragen, die ein Spieler selbst geschickt hat (nach Reconnect wiederherstellen). */
    @Transactional
    public List<Battle> findPendingRequestsFrom(String fromPlayerId, LocalDateTime now) {
        List<Battle> pending = battleRepository.findRequestedFromSince(fromPlayerId, now.minus(REQUEST_TIMEOUT));
        for (Battle b : pending) {
            b.getToPlayer().getId();
            b.getChallenge().getText();
            if (b.getChallenge().getChallengeCategory() != null) {
                b.getChallenge().getChallengeCategory().getName();
            }
        }
        return pending;
    }

    /** Laufende Battles eines Spielers, z.B. um sie nach einem App-Neustart wieder anzuzeigen. */
    @Transactional
    public List<Battle> findRunningBattlesFor(String playerId) {
        List<String> notRunning = new java.util.ArrayList<>(FINAL_STATUSES);
        notRunning.add("REQUESTED");
        List<Battle> running = battleRepository.findRunningFor(playerId, notRunning,
                LocalDateTime.now().minus(ACTIVE_BATTLE_TIMEOUT));
        for (Battle b : running) {
            b.getFromPlayer().getId();
            b.getToPlayer().getId();
            b.getChallenge().getText();
            if (b.getChallenge().getChallengeCategory() != null) {
                b.getChallenge().getChallengeCategory().getName();
            }
        }
        return running;
    }

    /** Angenommen und noch nicht beendet (abgelaufene Battles bricht der Timeout-Job ab). */
    @Transactional
    public boolean isInRunningBattle(String playerId) {
        List<String> notRunning = new java.util.ArrayList<>(FINAL_STATUSES);
        notRunning.add("REQUESTED");
        return battleRepository.existsRunningBattleFor(playerId, notRunning,
                LocalDateTime.now().minus(ACTIVE_BATTLE_TIMEOUT));
    }

    static boolean isExpired(Battle battle, LocalDateTime now) {
        return battle.getCreatedAt() != null
                && battle.getCreatedAt().isBefore(now.minus(REQUEST_TIMEOUT));
    }

    /**
     * Markiert ein Battle als DONE – aber nur beim ersten Aufruf.
     * Die Zeile wird dabei gesperrt, damit zwei gleichzeitige Auswertungen
     * (z.B. Aufgeben + Ergebnis) nicht beide Punkte vergeben.
     *
     * @return true, wenn dieser Aufruf das Battle beendet hat
     */
    @Transactional
    public boolean markDone(Long battleId) {
        Battle battle = battleRepository.findById(battleId, LockModeType.PESSIMISTIC_WRITE);
        if (battle == null || isFinal(battle.getStatus()) || "REQUESTED".equals(battle.getStatus())) {
            return false; // schon fertig/abgebrochen oder noch gar nicht angenommen
        }
        battle.setStatus("DONE");
        return true;
    }

    private static final java.util.Random RANDOM = new java.util.Random();

    Challenges pickChallenge(BattleMode mode, Long challengeId, String fromPlayerId, String toPlayerId) {
        if (mode == BattleMode.FRIENDLY) {
            if (challengeId == null) {
                throw new BattleRejectedException("Bitte eine Challenge wählen");
            }
            Challenges challenge = challengeRepository.findById(challengeId);
            if (challenge == null) {
                throw new IllegalArgumentException("challenge not found");
            }
            if (ChallengeRepository.isDisabled(challenge) || !challenge.isActive()) {
                throw new BattleRejectedException("Diese Challenge ist gerade nicht verfügbar");
            }
            return challenge;
        }
        List<Challenges> pool = challengeRepository.findChallengesByKat(
                        mode.isQuiz() ? BattleMode.KNOWLEDGE_CATEGORY : BattleMode.REALLIFE_CATEGORY)
                .stream()
                .filter(c -> !mode.isQuiz() || c.getCorrectIndex() != null)
                // Sprint gibt es nur im Friendly
                .filter(c -> !ChallengeRepository.isFriendlyOnly(c))
                // Android: keine Schrei-, Liegestütz- oder Foto-Challenge, solange einer der beiden Android hat
                .filter(c -> mode.isQuiz() || appClients.fitsBoth(c, fromPlayerId, toPlayerId))
                // nichts, was ein Handy nicht messen kann (z. B. Kompass ohne Magnetfeld-Sensor)
                .filter(c -> mode.isQuiz() || !lacksSensor(c, fromPlayerId, toPlayerId))
                .toList();
        // Chaos-Stunde „Nur Schreien“: Real-Life nur die Schrei-Challenge (falls es sie gibt)
        if (mode == BattleMode.RANKED_REALLIFE && chaos.active(control.ChaosService.Rule.SCREAM_ONLY)) {
            List<Challenges> scream = pool.stream().filter(c -> c.getText() != null && c.getText().startsWith("Schrei-Challenge")).toList();
            if (!scream.isEmpty()) pool = scream;
        }
        if (pool.isEmpty()) {
            throw new BattleRejectedException("Für diese Liga gibt es noch keine Challenges");
        }
        if (mode.isQuiz()) {
            // erste Quiz-Frage: eine, die beide zuletzt nicht hatten
            return quizHistory.freshFirst(pool, RANDOM, fromPlayerId, toPlayerId).get(0);
        }
        return pool.get(RANDOM.nextInt(pool.size()));
    }

    private boolean lacksSensor(Challenges c, String fromPlayerId, String toPlayerId) {
        MetricResults.Kind kind = MetricResults.Kind.forChallenge(c);
        return kind != null && appClients.someoneLacks(kind.key, fromPlayerId, toPlayerId);
    }

    /** Zufällige Wissensfragen für die Quiz-Show (ohne Wiederholung, die erste ist die des Battles). */
    @Transactional
    public List<Challenges> quizQuestions(Long battleId, int count) {
        Battle battle = battleRepository.findById(battleId);
        String[] players = battle == null ? new String[0]
                : new String[]{battle.getFromPlayer().getId(), battle.getToPlayer().getId()};
        List<Challenges> pool = quizHistory.freshFirst(challengeRepository.findChallengesByKat(BattleMode.KNOWLEDGE_CATEGORY)
                .stream().filter(c -> c.getCorrectIndex() != null).toList(), RANDOM, players);
        List<Challenges> result = new java.util.ArrayList<>();
        if (battle != null && battle.getChallenge() != null && battle.getChallenge().getCorrectIndex() != null) {
            result.add(battle.getChallenge());
        }
        for (Challenges c : pool) {
            if (result.size() >= count) break;
            if (result.stream().noneMatch(r -> r.getId() == c.getId())) result.add(c);
        }
        result.forEach(c -> { c.getText(); c.getOptionA(); c.getOptionB(); c.getOptionC(); c.getOptionD(); });
        quizHistory.remember(result, players);
        return result;
    }

    /** So viele Liga-Battles pro Paar und Tag (Wien) geben Trophäen, damit sich zwei Spieler nicht hochspielen. */
    public static final int RATED_PER_PAIR_AND_DAY = 3;

    /** Wie viele gewertete Liga-Battles die beiden heute noch haben (0 = das nächste zählt nicht). */
    @Transactional
    public int ratedLeftToday(String playerA, String playerB) {
        return ratedLeft(playerA, playerB, LocalDateTime.now(), null);
    }

    /**
     * Wie viele gewertete Battles vor diesem noch frei waren (0 = dieses zählt nicht), null bei Friendly und Übung.
     * Es zählt der Tag der Anfrage: so gilt auch über Mitternacht, was vorher angezeigt wurde.
     */
    @Transactional
    public Integer ratedLeft(Battle battle) {
        if (!BattleMode.from(battle.getType()).isRanked() || PracticeBot.isPractice(battle)) return null;
        return ratedLeft(battle.getFromPlayer().getId(), battle.getToPlayer().getId(), battle.getCreatedAt(), battle.getId());
    }

    private int ratedLeft(String playerA, String playerB, LocalDateTime at, Long exceptBattleId) {
        LocalDateTime[] day = viennaDay(at, java.time.ZoneId.systemDefault());
        long rated = battleRepository.countRatedBetween(playerA, playerB, day[0], day[1], exceptBattleId);
        return (int) Math.max(0, RATED_PER_PAIR_AND_DAY - rated);
    }

    /** Anfang und Ende des Wiener Kalendertags, beides in der Zeitzone des Servers (so speichert die DB die Zeiten). */
    static LocalDateTime[] viennaDay(LocalDateTime at, java.time.ZoneId serverZone) {
        java.time.ZoneId vienna = ActivityTracker.ZONE;
        java.time.LocalDate day = at.atZone(serverZone).withZoneSameInstant(vienna).toLocalDate();
        return new LocalDateTime[] {
                day.atStartOfDay(vienna).withZoneSameInstant(serverZone).toLocalDateTime(),
                day.plusDays(1).atStartOfDay(vienna).withZoneSameInstant(serverZone).toLocalDateTime()
        };
    }

    /**
     * Ergebnis verbuchen – Gewinner über die Spieler-ID (Namen können doppelt vorkommen).
     * Friendly: es geht um nichts. Liga: Trophäen der Liga (+/-), der Sieger bekommt seinen
     * Trophäen-Gewinn zusätzlich als Punkte (Währung für den Shop).
     * Ab dem 4. gewerteten Battle desselben Paars am Tag gibt es in der Liga nichts mehr.
     */
    @Transactional
    public void finalizeResult(Long battleId, String winnerPlayerId) {

        Battle battle = battleRepository.findById(battleId);
        if (battle == null) throw new IllegalArgumentException("battle not found");

        Player from = battle.getFromPlayer();
        Player to   = battle.getToPlayer();

        Player winner;
        Player loser;

        if (winnerPlayerId != null && winnerPlayerId.equals(from.getId())) {
            winner = from;
            loser  = to;
        } else if (winnerPlayerId != null && winnerPlayerId.equals(to.getId())) {
            winner = to;
            loser  = from;
        } else {
            throw new IllegalArgumentException("winnerPlayerId does not match battle players");
        }

        BattleMode mode = BattleMode.from(battle.getType());
        Integer ratedLeft = ratedLeft(battle);
        if (ratedLeft == null || ratedLeft == 0) {
            battle.setWinner(winner);
            battle.setStatus("DONE");
            battle.setWinnerPointsDelta(0);
            battle.setLoserPointsDelta(0);
            System.out.printf("finalizeResult (Friendly/Übung/Tageslimit): winner=%s – keine Trophäen%n", winner.getName());
            return;
        }

        // Beide sperren (feste Reihenfolge), damit gleichzeitige Buchungen nicht verloren gehen
        java.util.stream.Stream.of(winner.getId(), loser.getId()).sorted().forEach(playerRepository::lockFresh);

        int loserBefore = loser.trophiesFor(mode);
        var trophyDelta = control.TrophyMath.delta(winner.trophiesFor(mode), loserBefore);
        int winnerDelta = trophyDelta.winnerDelta();
        // Chaos-Stunde „Doppelte Trophäen“: der Sieger bekommt das Doppelte (der Verlierer verliert nicht mehr)
        if (chaos.active(control.ChaosService.Rule.DOUBLE_TROPHIES)) winnerDelta *= 2;
        int loserDelta = trophyDelta.loserDelta();
        winner.setTrophiesFor(mode, winner.trophiesFor(mode) + winnerDelta);
        loser.setTrophiesFor(mode, loserBefore + loserDelta);
        // Kopfgeld: wer den Träger besiegt, kassiert Bonus-Trophäen und trägt es ab jetzt selbst
        int bounty = bountyService.claimIfHolder(winner, loser);
        if (bounty > 0) {
            winner.setTrophiesFor(mode, winner.trophiesFor(mode) + bounty);
            winnerDelta += bounty;
            battle.setBountyBonus(bounty);
        }
        // Sieger verdient seinen Trophäen-Gewinn auch als Punkte (Währung)
        winner.setPoints(winner.getPoints() + Math.max(0, winnerDelta));
        // Figuren-Stufe: Liga-Siege mit der gewählten Figur
        int levelUp = characterLevel.addWin(winner);
        if (levelUp > 0) battle.setWinnerLevelUp(levelUp);

        battle.setWinner(winner);
        battle.setStatus("DONE");

        battle.setWinnerPointsDelta(winnerDelta);
        battle.setLoserPointsDelta(loserDelta);

        System.out.printf("finalizeResult (%s): winner=%s %+d, loser=%s %+d Trophäen%n",
                mode, winner.getName(), winnerDelta, loser.getName(), loserDelta);

    }



    public List<Battle> getIncomingBattles(String playerId) {
        return battleRepository.findIncoming(playerId);
    }

    public List<Battle> getOpenBattles(String playerId) {
        return battleRepository.findOpen(playerId);
    }

    @Transactional
    public String rankNameForPoints(int points) {
        List<Rank> ranks = rankRepository.getAllRanks()
                .stream()
                .sorted(Comparator.comparingInt(Rank::getMin))
                .toList();

        Rank r = rankRepository.rankForPoints(points, ranks);
        return r != null ? r.getName() : "Unranked";
    }

}
