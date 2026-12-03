package boundary;

import entity.RoadmapDoc;
import entity.RoadmapStory;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Dokumente der Roadmap: Entscheidungen, Zusammenfassungen, Sprint-Protokolle … als Markdown-Text oder hochgeladene Datei.
 * Das Dashboard zeigt Markdown, PDFs und Bilder direkt an; andere Dateien gibt es nur zum Herunterladen.
 */
@Path("/api/admin/roadmap/docs")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed("admin")
public class AdminRoadmapDocResource {

    static final List<String> KINDS = List.of("ENTSCHEIDUNG", "ZUSAMMENFASSUNG", "PROTOKOLL", "ANLEITUNG", "SONSTIGES");
    static final int MAX_FILE = 8 * 1024 * 1024;
    static final int MAX_TEXT = 200_000;
    /** Nur diese Typen zeigt der Browser direkt an; alles andere wird als Download ausgeliefert (kein HTML/SVG mit Skripten). */
    static final Set<String> INLINE_TYPES = Set.of("application/pdf", "image/png", "image/jpeg", "image/gif", "image/webp",
            "text/plain", "text/markdown");

    /** story = Schlüssel einer Story, nur im Startpaket (roadmap-docs.json); im Dashboard storyId */
    public record DocInput(String ref, String title, String kind, List<String> tags, Long storyId, String story,
                           String content) {}

    /** content nur beim einzelnen Dokument, in der Liste stattdessen excerpt */
    public record DocDTO(long id, String title, String kind, List<String> tags, Long storyId, String fileName,
                         String contentType, Integer fileSize, String excerpt, String content, Instant createdAt,
                         Instant updatedAt) {}

    @Inject
    EntityManager em;

    @GET
    public List<DocDTO> list() {
        return em.createQuery("SELECT d FROM RoadmapDoc d", RoadmapDoc.class).getResultStream()
                .sorted(Comparator.comparing(RoadmapDoc::getUpdatedAt).reversed())
                .map(d -> toDTO(d, false)).toList();
    }

    @GET
    @Path("/{id}")
    public DocDTO get(@PathParam("id") long id) {
        return toDTO(find(id), true);
    }

    @POST
    @Transactional
    public DocDTO create(DocInput in) {
        RoadmapDoc d = new RoadmapDoc();
        apply(d, in, storyId(in));
        em.persist(d);
        return toDTO(d, true);
    }

    @PUT
    @Path("/{id}")
    @Transactional
    public DocDTO update(@PathParam("id") long id, DocInput in) {
        RoadmapDoc d = find(id);
        apply(d, in, storyId(in));
        return toDTO(d, true);
    }

    /** Datei anhängen oder ersetzen: Rumpf = Datei, Content-Type wie die Datei, Name als ?name=… (höchstens 8 MB). */
    @PUT
    @Path("/{id}/file")
    @Consumes(MediaType.WILDCARD)
    @Transactional
    public DocDTO upload(@PathParam("id") long id, @QueryParam("name") String name,
                         @HeaderParam(HttpHeaders.CONTENT_TYPE) String type, byte[] body) {
        RoadmapDoc d = find(id);
        if (body == null || body.length == 0) throw new WebApplicationException("Leere Datei", 400);
        if (body.length > MAX_FILE) throw new WebApplicationException("Datei zu groß (höchstens 8 MB)", 413);
        String fileName = AdminRoadmapResource.trim(name).replaceAll("[\\\\/\\r\\n\"]", "_");
        if (fileName.isEmpty()) fileName = "datei";
        if (fileName.length() > 160) fileName = fileName.substring(fileName.length() - 160);
        String mime = type == null ? "" : type.split(";")[0].trim().toLowerCase();
        d.setData(body);
        d.setFileName(fileName);
        d.setContentType(INLINE_TYPES.contains(mime) ? mime : "application/octet-stream");
        d.setFileSize(body.length);
        d.setUpdatedAt(Instant.now());
        return toDTO(d, true);
    }

    @GET
    @Path("/{id}/file")
    @Produces(MediaType.WILDCARD)
    public Response file(@PathParam("id") long id) {
        RoadmapDoc d = find(id);
        byte[] data = em.createQuery("SELECT d.data FROM RoadmapDoc d WHERE d.id = :id", byte[].class)
                .setParameter("id", id).getSingleResult();
        if (data == null) throw new WebApplicationException("Keine Datei", 404);
        String type = d.getContentType() == null ? "application/octet-stream" : d.getContentType();
        String disposition = INLINE_TYPES.contains(type) ? "inline" : "attachment";
        return Response.ok(data, type)
                .header("Content-Disposition", disposition + "; filename*=UTF-8''"
                        + URLEncoder.encode(d.getFileName(), StandardCharsets.UTF_8).replace("+", "%20"))
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "sandbox")
                .build();
    }

    @DELETE
    @Path("/{id}")
    @Transactional
    public void delete(@PathParam("id") long id) {
        em.remove(find(id));
    }

    private RoadmapDoc find(long id) {
        RoadmapDoc d = em.find(RoadmapDoc.class, id);
        if (d == null) throw new WebApplicationException("Dokument nicht gefunden", 404);
        return d;
    }

    private Long storyId(DocInput in) {
        if (in == null || in.storyId() == null) return null;
        if (em.find(RoadmapStory.class, in.storyId()) == null) throw new WebApplicationException("Story nicht gefunden", 400);
        return in.storyId();
    }

    static void apply(RoadmapDoc d, DocInput in, Long storyId) {
        if (in == null) throw new WebApplicationException("Leere Anfrage", 400);
        String title = AdminRoadmapResource.trim(in.title());
        if (title.length() < 3 || title.length() > 120) throw new WebApplicationException("Titel: 3–120 Zeichen", 400);
        String kind = in.kind() == null ? "SONSTIGES" : in.kind();
        if (!KINDS.contains(kind)) throw new WebApplicationException("Art: " + String.join(", ", KINDS), 400);
        String content = in.content() == null ? "" : in.content();
        if (content.length() > MAX_TEXT) throw new WebApplicationException("Text: höchstens 200.000 Zeichen", 400);
        d.setTitle(title);
        d.setKind(kind);
        d.setTagsJson(AdminRoadmapResource.write(AdminRoadmapResource.tags(in.tags())));
        d.setStoryId(storyId);
        d.setContent(content.isBlank() ? null : content);
        d.setUpdatedAt(Instant.now());
    }

    /** Anfang des Texts ohne Markdown-Zeichen, Überschriften und Kopfzeilen (die Kachel zeigt den Titel), für die Liste */
    static String excerpt(String content) {
        if (content == null) return null;
        // Überschriften und Kopfzeilen wie „**Datum:** …“ oder „**Sprintende: …**“ zeigen nichts vom Inhalt
        String plain = content.replaceAll("(?m)^\\s*(#{1,6}\\s.*|\\*\\*[^*\\n]+:\\*\\*.*|\\*\\*[^*\\n]+\\*\\*\\s*)$", "").replaceAll("(?m)^\\s*(#{1,6}|>|[-*+]|\\d+\\.|\\|)\\s?", " ")
                .replaceAll("[*_`|]|-{3,}", "")
                .replaceAll("\\[([^\\]]*)\\]\\([^)]*\\)", "$1")
                .replaceAll("\\s+", " ").trim();
        return plain.length() > 220 ? plain.substring(0, 220).trim() + " …" : plain;
    }

    static DocDTO toDTO(RoadmapDoc d, boolean withContent) {
        return new DocDTO(d.getId(), d.getTitle(), d.getKind(), AdminRoadmapResource.readTags(d.getTagsJson()), d.getStoryId(),
                d.getFileName(), d.getContentType(), d.getFileSize(), excerpt(d.getContent()),
                withContent ? d.getContent() : null, d.getCreatedAt(), d.getUpdatedAt());
    }
}
