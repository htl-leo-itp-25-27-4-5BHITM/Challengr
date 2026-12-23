package entity;

import jakarta.persistence.*;

import java.time.Instant;

/**
 * Gewerteter Messwert eines Spielers in einem Battle (z. B. Meter, Millisekunden), höchstens einer pro Spieler und Battle.
 * Welche Einheit gilt und ob mehr oder weniger besser ist, steht in {@code MetricResults.Kind}.
 */
@Entity
@Table(name = "battle_metric",
        uniqueConstraints = @UniqueConstraint(columnNames = {"battle_id", "player_id"}),
        indexes = @Index(name = "idx_battle_metric_player", columnList = "player_id"))
public class BattleMetric {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "battle_id", nullable = false)
    private Long battleId;

    @Column(name = "player_id", length = 128, nullable = false)
    private String playerId;

    /** {@code MetricResults.Kind.key}, z. B. "sprint" */
    @Column(name = "metric_kind", length = 32, nullable = false)
    private String kind;

    @Column(name = "metric_value", nullable = false)   // "value" ist in manchen Datenbanken reserviert
    private double value;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public BattleMetric() {}

    public BattleMetric(Long battleId, String playerId, String kind, double value) {
        this.battleId = battleId;
        this.playerId = playerId;
        this.kind = kind;
        this.value = value;
    }

    public Long getBattleId() { return battleId; }
    public String getPlayerId() { return playerId; }
    public String getKind() { return kind; }
    public double getValue() { return value; }
    public Instant getCreatedAt() { return createdAt; }
}
