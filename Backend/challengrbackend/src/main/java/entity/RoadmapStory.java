package entity;

import jakarta.persistence.*;

import java.time.Instant;
import java.time.LocalDate;

/** User Story der Roadmap im Dashboard (Planung fürs Team). Unterpunkte und Schlagwörter stehen als JSON in tasks_json/tags_json. */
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

    /** Schlagwörter als JSON-Liste, z. B. ["Karte","GitHub"] */
    @Column(name = "tags_json", columnDefinition = "text default '[]' not null")
    private String tagsJson = "[]";

    /** Sprint oder Abschnitt, z. B. „Sprint 3 · 19.11.–03.12.2025“ */
    @Column(length = 40)
    private String sprint;

    /** Nummer des alten GitHub-Issues, falls die Story von dort stammt */
    @Column(name = "github_issue")
    private Integer githubIssue;

    /** Tag, an dem die Story nach „Erledigt“ kam */
    @Column(name = "done_on")
    private LocalDate doneOn;

    /** Fester Schlüssel aus roadmap-start.json (z. B. „gh-28“) fürs Abgleichen; null = im Dashboard angelegt */
    @Column(length = 40)
    private String ref;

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
    public String getTagsJson() { return tagsJson == null ? "[]" : tagsJson; }
    public void setTagsJson(String tagsJson) { this.tagsJson = tagsJson; }
    public String getSprint() { return sprint; }
    public void setSprint(String sprint) { this.sprint = sprint; }
    public Integer getGithubIssue() { return githubIssue; }
    public void setGithubIssue(Integer githubIssue) { this.githubIssue = githubIssue; }
    public LocalDate getDoneOn() { return doneOn; }
    public void setDoneOn(LocalDate doneOn) { this.doneOn = doneOn; }
    public String getRef() { return ref; }
    public void setRef(String ref) { this.ref = ref; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
