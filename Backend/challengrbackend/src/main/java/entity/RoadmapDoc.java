package entity;

import jakarta.persistence.*;

import java.time.Instant;

/**
 * Dokument der Roadmap im Dashboard: Entscheidungen, Zusammenfassungen, Sprint-Protokolle.
 * Text (Markdown) steht in content, eine hochgeladene Datei (PDF, Bild …) in data.
 */
@Entity
@Table(name = "roadmap_doc")
public class RoadmapDoc {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String title;

    /** ENTSCHEIDUNG, ZUSAMMENFASSUNG, PROTOKOLL, ANLEITUNG oder SONSTIGES (AdminRoadmapDocResource.KINDS) */
    @Column(nullable = false, length = 16)
    private String kind;

    @Column(name = "tags_json", columnDefinition = "text default '[]' not null")
    private String tagsJson = "[]";

    /** Zugehörige Story (roadmap_story.id), null = allgemein */
    @Column(name = "story_id")
    private Long storyId;

    /** Markdown-Text */
    @Column(columnDefinition = "TEXT")
    private String content;

    @Column(name = "file_name", length = 160)
    private String fileName;

    @Column(name = "content_type", length = 100)
    private String contentType;

    @Column(name = "file_size")
    private Integer fileSize;

    @Basic(fetch = FetchType.LAZY)
    @Column(length = 10_485_760)
    private byte[] data;

    /** Fester Schlüssel aus roadmap-docs.json fürs Abgleichen; null = im Dashboard angelegt */
    @Column(length = 40)
    private String ref;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at")
    private Instant updatedAt = Instant.now();

    public RoadmapDoc() {}

    public Long getId() { return id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getKind() { return kind; }
    public void setKind(String kind) { this.kind = kind; }
    public String getTagsJson() { return tagsJson == null ? "[]" : tagsJson; }
    public void setTagsJson(String tagsJson) { this.tagsJson = tagsJson; }
    public Long getStoryId() { return storyId; }
    public void setStoryId(Long storyId) { this.storyId = storyId; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }
    public String getContentType() { return contentType; }
    public void setContentType(String contentType) { this.contentType = contentType; }
    public Integer getFileSize() { return fileSize; }
    public void setFileSize(Integer fileSize) { this.fileSize = fileSize; }
    public byte[] getData() { return data; }
    public void setData(byte[] data) { this.data = data; }
    public String getRef() { return ref; }
    public void setRef(String ref) { this.ref = ref; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
