package entity;

import jakarta.persistence.*;

import java.time.Instant;

/** User Story der Roadmap im Dashboard (Planung fürs Team). Die Unterpunkte stehen als JSON in tasks_json. */
@Entity
@Table(name = "roadmap_story")
public class RoadmapStory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String title;

    /** „Als … möchte ich …, damit …“ */
    @Column(columnDefinition = "TEXT")
    private String story;

    /** Bereich, z. B. App, Backend, Dashboard, Betrieb */
    @Column(length = 32)
    private String area;

    /** JETZT, NAECHSTES, SPAETER oder ERLEDIGT (AdminRoadmapResource.LANES) */
    @Column(nullable = false, length = 16)
    private String lane;

    /** MUSS, SOLL oder KANN */
    @Column(nullable = false, length = 8)
    private String priority;

    /** Zeitpunkt in Worten, z. B. „Dezember“ oder „vor dem Schul-Test“ */
    @Column(length = 40)
    private String target;

    /** Story Points (Aufwand), 0 = nicht geschätzt */
    private int points;

    @Column(name = "tasks_json", columnDefinition = "TEXT", nullable = false)
    private String tasksJson = "[]";

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at")
    private Instant updatedAt = Instant.now();

    public RoadmapStory() {}

    public Long getId() { return id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getStory() { return story; }
    public void setStory(String story) { this.story = story; }
    public String getArea() { return area; }
    public void setArea(String area) { this.area = area; }
    public String getLane() { return lane; }
    public void setLane(String lane) { this.lane = lane; }
    public String getPriority() { return priority; }
    public void setPriority(String priority) { this.priority = priority; }
    public String getTarget() { return target; }
    public void setTarget(String target) { this.target = target; }
    public int getPoints() { return points; }
    public void setPoints(int points) { this.points = points; }
    public String getTasksJson() { return tasksJson; }
    public void setTasksJson(String tasksJson) { this.tasksJson = tasksJson; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
