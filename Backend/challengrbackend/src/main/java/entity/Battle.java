package entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** Indizes: Postgres legt für Fremdschlüssel keine an – ohne sie liest jede Battle-Abfrage eines Spielers die ganze Tabelle. */
@Entity
@Table(indexes = {
        @Index(name = "idx_battle_from_player", columnList = "from_player_id"),
        @Index(name = "idx_battle_to_player", columnList = "to_player_id"),
        @Index(name = "idx_battle_status", columnList = "status")
})
public class Battle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "from_player_id", nullable = false)
    private Player fromPlayer;

    @ManyToOne
    @JoinColumn(name = "to_player_id", nullable = false)
    private Player toPlayer;

    @ManyToOne
    @JoinColumn(name = "challenge_id", nullable = false)
    private Challenges challenge;

    @ManyToOne
    @JoinColumn(name = "category_id", nullable = false)
    private ChallengeCategory category;

    // NEW: Gewinner des Battles
    @ManyToOne
    @JoinColumn(name = "winner_id")
    private Player winner;

    private String status;   // REQUESTED, ACCEPTED, DONE, ...
    private String type;     // NORMAL, ...

    private Double targetLatitude;
    private Double targetLongitude;

    private Integer winnerPointsDelta;

    /** Kopfgeld, das der Sieger mit diesem Battle kassiert hat (steckt schon in winnerPointsDelta), sonst null. */
    private Integer bountyBonus;

    /** Neue Figuren-Stufe des Siegers, wenn dieser Sieg ihn eine Stufe höher gebracht hat, sonst null. */
    private Integer winnerLevelUp;
    private Integer loserPointsDelta;


    private LocalDateTime createdAt = LocalDateTime.now();

    // Letzte Status-Änderung – damit hängende Battles erkannt werden
    private LocalDateTime statusChangedAt = LocalDateTime.now();

    // --- Getter/Setter ---

    public Long getId() {
        return id;
    }

    public Player getFromPlayer() {
        return fromPlayer;
    }

    public void setFromPlayer(Player fromPlayer) {
        this.fromPlayer = fromPlayer;
    }

    public Player getToPlayer() {
        return toPlayer;
    }

    public void setToPlayer(Player toPlayer) {
        this.toPlayer = toPlayer;
    }

    public Challenges getChallenge() {
        return challenge;
    }

    public void setChallenge(Challenges challenge) {
        this.challenge = challenge;
    }

    public ChallengeCategory getCategory() {
        return category;
    }

    public void setCategory(ChallengeCategory category) {
        this.category = category;
    }

    public Player getWinner() {
        return winner;
    }

    public void setWinner(Player winner) {
        this.winner = winner;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        if (!java.util.Objects.equals(this.status, status)) {
            this.statusChangedAt = LocalDateTime.now();
        }
        this.status = status;
    }

    public LocalDateTime getStatusChangedAt() {
        return statusChangedAt;
    }

    public void setStatusChangedAt(LocalDateTime statusChangedAt) {
        this.statusChangedAt = statusChangedAt;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public Integer getWinnerPointsDelta() {
        return winnerPointsDelta;
    }

    public void setWinnerPointsDelta(Integer winnerPointsDelta) {
        this.winnerPointsDelta = winnerPointsDelta;
    }

    public Integer getWinnerLevelUp() {
        return winnerLevelUp;
    }

    public void setWinnerLevelUp(Integer winnerLevelUp) {
        this.winnerLevelUp = winnerLevelUp;
    }

    public Integer getBountyBonus() {
        return bountyBonus;
    }

    public void setBountyBonus(Integer bountyBonus) {
        this.bountyBonus = bountyBonus;
    }

    public Integer getLoserPointsDelta() {
        return loserPointsDelta;
    }

    public void setLoserPointsDelta(Integer loserPointsDelta) {
        this.loserPointsDelta = loserPointsDelta;
    }

    public Double getTargetLatitude() {
        return targetLatitude;
    }

    public void setTargetLatitude(Double targetLatitude) {
        this.targetLatitude = targetLatitude;
    }

    public Double getTargetLongitude() {
        return targetLongitude;
    }

    public void setTargetLongitude(Double targetLongitude) {
        this.targetLongitude = targetLongitude;
    }
}
