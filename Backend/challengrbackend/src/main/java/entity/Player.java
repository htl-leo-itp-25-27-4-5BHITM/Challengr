package entity;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.persistence.*;

import org.hibernate.annotations.DynamicUpdate;

import java.time.Instant;

/**
 * {@code @DynamicUpdate}: nur geänderte Spalten schreiben. Standort-Meldungen kommen alle paar Sekunden und würden sonst
 * Trophäen, Coins oder Figur mit dem alten Stand überschreiben, wenn gleichzeitig ein Battle endet.
 */
@Entity
@DynamicUpdate
@Table(name = "player")
public class Player {

    @Id
    @JsonAlias("keycloakId")
    @Column(length = 128)
    private String id;

    private String name;
    private double longitude;
    private double latitude;

    // NEU: Punkte, Default 0
    private int points = 200;

    /** Trophäen der Liga (Quiz-Show und Real-Life zählen gemeinsam). */
    @Column(columnDefinition = "integer default 200 not null")
    private int trophies = 200;

    /** Höchster je erreichter Trophäen-Stand – Rang-Figuren bleiben frei, auch wenn man wieder abrutscht. */
    @Column(columnDefinition = "integer default 0 not null")
    private int highestTrophies = 200;

    private int consecutiveConflicts = 0;

    @Column(length = 255)
    private String profileStatus;

    @Column(columnDefinition = "TEXT")
    private String badgesJson;

    private Double bestLoudness;

    /**
     * If set and in the future, the player is considered banned.
     * The actual login access is enforced by disabling the Keycloak user.
     */
    private Instant banUntil;

    /** Gewählte Spielfigur (z.B. "sir-brecht"); null = App-Standard. */
    @Column(length = 32)
    private String character;

    @Column(length = 1024)
    private String banReason;

    /** Zuletzt aktiv (Position, Anfrage, WebSocket). Wer länger weg ist, taucht bei "nearby" nicht auf. */
    private Instant lastSeenAt;

    /** Wann das Konto angelegt wurde (ältere Konten: null – dann zählt die erste Aktivität). */
    private Instant createdAt;

    /** Für Fremde unsichtbar, weder bei nearby noch per WebSocket. Auch bei "Nur Freunde" gesetzt: alter Code zeigt dann zu wenig, nie zu viel. */
    @Column(columnDefinition = "boolean default false not null")
    private boolean invisible = false;

    /** Bewusst gewählte Stufe (entity.MapVisibility); null = noch nie gefragt, dann gilt {@link #invisible}. */
    @Column(name = "map_visibility", length = 16)
    private String mapVisibility;

    /** Goldener Rahmen fürs volle Sticker-Album – sehen auch die anderen auf der Karte. */
    @Column(name = "gold_frame", columnDefinition = "boolean default false not null")
    private boolean goldFrame = false;

    /** Kopfgeld: seit wann dieser Spieler es trägt (immer höchstens einer), sonst null. */
    @Column(name = "bounty_since")
    private Instant bountySince;

    /** Stufe der gerade gewählten Figur (1–10, control.CharacterLevel) – damit die Karte die Aura ohne Extra-Abfrage zeigt. */
    @Column(name = "character_level", columnDefinition = "integer default 1 not null")
    private int characterLevel = 1;

    /** Geheimnis Glitch: Übungs-Quiz-Shows in Folge mit 0 Punkten, und ob Glitch schon frei ist */
    @Column(name = "glitch_streak", columnDefinition = "integer default 0 not null")
    private int glitchStreak = 0;

    @Column(name = "glitch_unlocked", columnDefinition = "boolean default false not null")
    private boolean glitchUnlocked = false;


    /** Wie oft dieser Spieler ein Kopfgeld kassiert hat. */
    @Column(name = "bounties_claimed", columnDefinition = "integer default 0 not null")
    private int bountiesClaimed = 0;

    public Player(String name, double longitude, double latitude) {
        this.name = name;
        this.longitude = longitude;
        this.latitude = latitude;
    }

    public Player() {}

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public double getLongitude() {
        return longitude;
    }

    public void setLongitude(double longitude) {
        this.longitude = longitude;
    }

    public double getLatitude() {
        return latitude;
    }

    public void setLatitude(double latitude) {
        this.latitude = latitude;
    }

    // NEU: Punkte-Getter/Setter

    public int getPoints() {
        return points;
    }

    public void setPoints(int points) {
        this.points = points;
    }

    public int getConsecutiveConflicts() {
        return consecutiveConflicts;
    }

    public void setConsecutiveConflicts(int consecutiveConflicts) {
        this.consecutiveConflicts = consecutiveConflicts;
    }

    public String getProfileStatus() {
        return profileStatus;
    }

    public void setProfileStatus(String profileStatus) {
        this.profileStatus = profileStatus;
    }

    public String getBadgesJson() {
        return badgesJson;
    }

    public void setBadgesJson(String badgesJson) {
        this.badgesJson = badgesJson;
    }

    public Double getBestLoudness() {
        return bestLoudness;
    }

    public void setBestLoudness(Double bestLoudness) {
        this.bestLoudness = bestLoudness;
    }

    public Instant getBanUntil() {
        return banUntil;
    }

    public void setBanUntil(Instant banUntil) {
        this.banUntil = banUntil;
    }

    public String getBanReason() {
        return banReason;
    }

    public void setBanReason(String banReason) {
        this.banReason = banReason;
    }

    public String getCharacter() {
        return character;
    }

    public void setCharacter(String character) {
        this.character = character;
    }

    public int getTrophies() {
        return trophies;
    }

    public void setTrophies(int trophies) {
        this.trophies = Math.max(0, trophies); // nie ins Minus
        this.highestTrophies = Math.max(highestTrophies, trophies);
    }

    /** Nur für Admin-Korrekturen: Rekord direkt setzen (z. B. nach einer falschen Test-Gutschrift). */
    public void setHighestTrophies(int highestTrophies) {
        this.highestTrophies = Math.max(0, highestTrophies);
    }

    /** Höchster je erreichter Stand (mindestens der aktuelle – ältere Konten haben hier noch 0). */
    public int getHighestTrophies() {
        return Math.max(highestTrophies, trophies);
    }

    /** Liga-Trophäen für einen Modus: beide Liga-Modi teilen sich einen Stand, Friendly → 0. */
    public int trophiesFor(control.BattleMode mode) {
        return mode.isRanked() ? trophies : 0;
    }

    public void setTrophiesFor(control.BattleMode mode, int value) {
        if (mode.isRanked()) setTrophies(value);
    }

    public Instant getLastSeenAt() {
        return lastSeenAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public void setLastSeenAt(Instant lastSeenAt) {
        this.lastSeenAt = lastSeenAt;
    }

    public boolean isInvisible() {
        return invisible;
    }

    /** Alter Schalter: gilt als "Niemand" bzw. "Alle", zählt aber nicht als Antwort auf die Frage nach der Stufe. */
    public void setInvisible(boolean invisible) {
        this.invisible = invisible;
        if (mapVisibility != null) mapVisibility = (invisible ? MapVisibility.NOBODY : MapVisibility.EVERYONE).name();
    }

    /** Gewählte Stufe, null = noch nie gefragt. */
    public String getMapVisibility() {
        return mapVisibility;
    }

    public void chooseVisibility(MapVisibility choice) {
        this.mapVisibility = choice.name();
        this.invisible = choice != MapVisibility.EVERYONE;
    }

    /** Stufe, die gerade gilt (auch ohne Antwort). */
    public MapVisibility effectiveVisibility() {
        if (!invisible) return MapVisibility.EVERYONE;
        return MapVisibility.FRIENDS.name().equals(mapVisibility) ? MapVisibility.FRIENDS : MapVisibility.NOBODY;
    }

    /** Darf ein Freund bzw. ein Fremder den Spieler auf der Karte sehen? */
    public boolean isVisibleTo(boolean friend) {
        return !invisible || (friend && effectiveVisibility() == MapVisibility.FRIENDS);
    }

    public boolean hasGoldFrame() {
        return goldFrame;
    }

    public void setGoldFrame(boolean goldFrame) {
        this.goldFrame = goldFrame;
    }

    public Instant getBountySince() {
        return bountySince;
    }

    public void setBountySince(Instant bountySince) {
        this.bountySince = bountySince;
    }

    public boolean hasBounty() {
        return bountySince != null;
    }

    public int getCharacterLevel() {
        return Math.max(1, characterLevel);
    }

    public void setCharacterLevel(int characterLevel) {
        this.characterLevel = characterLevel;
    }

    public int getGlitchStreak() {
        return glitchStreak;
    }

    public void setGlitchStreak(int glitchStreak) {
        this.glitchStreak = glitchStreak;
    }

    public boolean isGlitchUnlocked() {
        return glitchUnlocked;
    }

    public void setGlitchUnlocked(boolean glitchUnlocked) {
        this.glitchUnlocked = glitchUnlocked;
    }


    public int getBountiesClaimed() {
        return bountiesClaimed;
    }

    public void setBountiesClaimed(int bountiesClaimed) {
        this.bountiesClaimed = bountiesClaimed;
    }
}
