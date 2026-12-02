package boundary;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import control.HotspotCatalog;
import entity.RoadmapDoc;
import entity.RoadmapStory;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;

import java.io.InputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

/**
 * Roadmap im Dashboard: User Stories mit Unterpunkten, eingeteilt in Jetzt / Als Nächstes / Später / Erledigt.
 * Nur Planung fürs Team – die App sieht davon nichts. Dokumente dazu: AdminRoadmapDocResource.
 */
@Path("/api/admin/roadmap")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed("admin")
public class AdminRoadmapResource {

    static final List<String> LANES = List.of("JETZT", "NAECHSTES", "SPAETER", "ERLEDIGT");
    static final List<String> PRIORITIES = List.of("MUSS", "SOLL", "KANN");

    static final ObjectMapper JSON = new ObjectMapper().findAndRegisterModules()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    /** Unterpunkt; tag = Bereich (z. B. Swift, Backend), issue = altes GitHub-Issue */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Task(String title, boolean done, String tag, Integer issue) {}

    /** ref nur im Startpaket (roadmap-start.json), sonst ignoriert */
    public record StoryInput(String ref, String title, String story, String area, String lane, String priority, String target,
                             int points, List<Task> tasks, List<String> tags, String sprint, Integer githubIssue,
                             LocalDate doneOn) {}

    /** ref = Schlüssel aus dem Startpaket (verbindet die Story mit roadmap-commits.json), null = im Dashboard angelegt */
    public record StoryDTO(long id, String ref, String title, String story, String area, String lane, String priority,
                           String target, int points, List<Task> tasks, List<String> tags, String sprint,
                           Integer githubIssue, LocalDate doneOn, Instant updatedAt) {}

    public record LaneInput(String lane) {}

    public record DoneInput(boolean done) {}

    /** Ergebnis des Abgleichs mit dem Startpaket; applied = false bei der Vorschau */
    public record SyncResult(boolean applied, int newStories, int movedToDone, int tasksChecked, int filled, int newDocs,
                             List<String> changes) {}

    @Inject
    EntityManager em;

    /** Alle Stories: nach Spalte; offene MUSS vor SOLL vor KANN, erledigte die neuesten zuerst. */
    @GET
    public List<StoryDTO> list() {
        return em.createQuery("SELECT s FROM RoadmapStory s", RoadmapStory.class).getResultStream()
                .sorted(Comparator.comparingInt((RoadmapStory s) -> LANES.indexOf(s.getLane()))
                        .thenComparingLong(s -> "ERLEDIGT".equals(s.getLane())
                                ? (s.getDoneOn() == null ? Long.MAX_VALUE : -s.getDoneOn().toEpochDay())
                                : PRIORITIES.indexOf(s.getPriority()))
                        .thenComparing(RoadmapStory::getId))
                .map(AdminRoadmapResource::toDTO).toList();
    }

    @POST
    @Transactional
    public StoryDTO create(StoryInput in) {
        RoadmapStory s = new RoadmapStory();
        apply(s, in);
        em.persist(s);
        return toDTO(s);
    }

    @PUT
    @Path("/{id}")
    @Transactional
    public StoryDTO update(@PathParam("id") long id, StoryInput in) {
        RoadmapStory s = find(id);
        apply(s, in);
        return toDTO(s);
    }

    /** In eine andere Spalte schieben. */
    @PUT
    @Path("/{id}/lane")
    @Transactional
    public StoryDTO move(@PathParam("id") long id, LaneInput in) {
        RoadmapStory s = find(id);
        setLane(s, lane(in == null ? null : in.lane()), null);
        s.setUpdatedAt(Instant.now());
        return toDTO(s);
    }

    /** Unterpunkt abhaken (index ab 0). */
    @PUT
    @Path("/{id}/tasks/{index}")
    @Transactional
    public StoryDTO check(@PathParam("id") long id, @PathParam("index") int index, DoneInput in) {
        RoadmapStory s = find(id);
        List<Task> tasks = new ArrayList<>(tasksOf(s));
        if (index < 0 || index >= tasks.size()) throw new WebApplicationException("Unterpunkt nicht gefunden", 404);
        Task t = tasks.get(index);
        tasks.set(index, new Task(t.title(), in != null && in.done(), t.tag(), t.issue()));
        s.setTasksJson(write(tasks));
        s.setUpdatedAt(Instant.now());
        return toDTO(s);
    }

    /** Commits mit ≈ Stunden, den Stories über ref zugeordnet (erzeugt von scripts/roadmap-commits.mjs, kommt mit dem Deploy). */
    @GET
    @Path("/commits")
    public String commits() {
        try (InputStream in = AdminRoadmapResource.class.getResourceAsStream("/roadmap-commits.json")) {
            return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("roadmap-commits.json nicht lesbar", e);
        }
    }

    @DELETE
    @Path("/{id}")
    @Transactional
    public void delete(@PathParam("id") long id) {
        em.createQuery("UPDATE RoadmapDoc d SET d.storyId = null WHERE d.storyId = :id").setParameter("id", id).executeUpdate();
        em.remove(find(id));
    }

    /**
     * Abgleich mit dem Startpaket (roadmap-start.json: Projektstand + alte GitHub-Stories, roadmap-docs.json: Dokumente).
     * Nur vorwärts: fehlende Stories und Dokumente anlegen, Stories nach „Erledigt“ schieben, Unterpunkte abhaken und leere
     * Felder füllen – nie etwas zurücksetzen oder überschreiben. Stories ohne Schlüssel mit gleichem Titel werden übernommen.
     */
    @POST
    @Path("/sync")
    @Consumes(MediaType.WILDCARD)
    @Transactional
    public SyncResult sync(@QueryParam("dryRun") boolean dryRun) {
        List<StoryInput> seed = readResource("/roadmap-start.json", new TypeReference<>() {});
        List<AdminRoadmapDocResource.DocInput> docSeed = readResource("/roadmap-docs.json", new TypeReference<>() {});
        List<RoadmapStory> all = em.createQuery("SELECT s FROM RoadmapStory s", RoadmapStory.class).getResultList();
        Map<String, RoadmapStory> byRef = new HashMap<>();
        for (RoadmapStory s : all) if (s.getRef() != null) byRef.put(s.getRef(), s);

        List<String> changes = new ArrayList<>();
        int created = 0, moved = 0, checked = 0, filled = 0, newDocs = 0;
        LocalDate today = LocalDate.now(HotspotCatalog.ZONE);

        for (StoryInput in : seed) {
            RoadmapStory s = byRef.get(in.ref());
            if (s == null) {
                s = all.stream().filter(o -> o.getRef() == null && o.getTitle().equalsIgnoreCase(in.title()))
                        .findFirst().orElse(null);
                if (s != null && !dryRun) s.setRef(in.ref());
            }
            if (s == null) {
                created++;
                changes.add("Neu: " + in.title());
                if (!dryRun) {
                    s = new RoadmapStory();
                    apply(s, in);
                    s.setRef(in.ref());
                    em.persist(s);
                    byRef.put(in.ref(), s);
                }
                continue;
            }
            byRef.put(in.ref(), s);
            List<String> what = new ArrayList<>();

            boolean toDone = "ERLEDIGT".equals(in.lane()) && !"ERLEDIGT".equals(s.getLane());
            if (toDone) {
                moved++;
                what.add("nach Erledigt");
                if (!dryRun) setLane(s, "ERLEDIGT", in.doneOn() == null ? today : in.doneOn());
            }

            List<Task> tasks = new ArrayList<>(tasksOf(s));
            int ticked = 0;
            for (Task t : in.tasks() == null ? List.<Task>of() : in.tasks()) {
                if (!t.done()) continue;
                for (int i = 0; i < tasks.size(); i++) {
                    Task c = tasks.get(i);
                    if (!c.done() && c.title().equalsIgnoreCase(t.title().trim())) {
                        tasks.set(i, new Task(c.title(), true, c.tag() == null ? t.tag() : c.tag(), c.issue() == null ? t.issue() : c.issue()));
                        ticked++;
                        break;
                    }
                }
            }
            if (ticked > 0) {
                checked += ticked;
                what.add(ticked + " abgehakt");
                if (!dryRun) s.setTasksJson(write(tasks));
            }

            List<String> fields = new ArrayList<>();
            if (tagsOf(s).isEmpty() && in.tags() != null && !in.tags().isEmpty()) {
                fields.add("Tags");
                if (!dryRun) s.setTagsJson(write(tags(in.tags())));
            }
            if (s.getSprint() == null && in.sprint() != null) {
                fields.add("Sprint");
                if (!dryRun) s.setSprint(trim(in.sprint()));
            }
            if (s.getGithubIssue() == null && in.githubIssue() != null) {
                fields.add("GitHub");
                if (!dryRun) s.setGithubIssue(in.githubIssue());
            }
            if (!toDone && "ERLEDIGT".equals(s.getLane()) && s.getDoneOn() == null && in.doneOn() != null) {
                fields.add("Datum");
                if (!dryRun) s.setDoneOn(in.doneOn());
            }
            if (!fields.isEmpty()) {
                filled++;
                what.add(String.join(", ", fields) + " ergänzt");
            }
            if (!what.isEmpty()) {
                changes.add(in.title() + ": " + String.join(" · ", what));
                if (!dryRun) s.setUpdatedAt(Instant.now());
            }
        }

        Set<String> docRefs = new HashSet<>(em.createQuery("SELECT d.ref FROM RoadmapDoc d WHERE d.ref IS NOT NULL", String.class)
                .getResultList());
        for (AdminRoadmapDocResource.DocInput in : docSeed) {
            if (docRefs.contains(in.ref())) continue;
            newDocs++;
            changes.add("Neues Dokument: " + in.title());
            if (!dryRun) {
                RoadmapStory story = in.story() == null ? null : byRef.get(in.story());
                RoadmapDoc d = new RoadmapDoc();
                AdminRoadmapDocResource.apply(d, in, story == null ? null : story.getId());
                d.setRef(in.ref());
                em.persist(d);
            }
        }
        return new SyncResult(!dryRun, created, moved, checked, filled, newDocs, changes);
    }

    private RoadmapStory find(long id) {
        RoadmapStory s = em.find(RoadmapStory.class, id);
        if (s == null) throw new WebApplicationException("Story nicht gefunden", 404);
        return s;
    }

    static void apply(RoadmapStory s, StoryInput in) {
        if (in == null) throw new WebApplicationException("Leere Anfrage", 400);
        String title = trim(in.title());
        if (title.length() < 3 || title.length() > 120) throw new WebApplicationException("Titel: 3–120 Zeichen", 400);
        String story = trim(in.story());
        if (story.length() > 2000) throw new WebApplicationException("Story: höchstens 2000 Zeichen", 400);
        String area = trim(in.area());
        if (area.length() > 32) throw new WebApplicationException("Bereich: höchstens 32 Zeichen", 400);
        String target = trim(in.target());
        if (target.length() > 40) throw new WebApplicationException("Zeitpunkt: höchstens 40 Zeichen", 400);
        String sprint = trim(in.sprint());
        if (sprint.length() > 40) throw new WebApplicationException("Sprint: höchstens 40 Zeichen", 400);
        String priority = in.priority() == null ? "SOLL" : in.priority();
        if (!PRIORITIES.contains(priority)) throw new WebApplicationException("Priorität: MUSS, SOLL oder KANN", 400);
        if (in.points() < 0 || in.points() > 100) throw new WebApplicationException("Story Points: 0–100", 400);
        if (in.githubIssue() != null && (in.githubIssue() < 1 || in.githubIssue() > 100_000))
            throw new WebApplicationException("GitHub-Issue: ungültige Nummer", 400);
        List<Task> tasks = new ArrayList<>();
        for (Task t : in.tasks() == null ? List.<Task>of() : in.tasks()) {
            String tt = trim(t.title());
            if (tt.isEmpty()) continue;
            if (tt.length() > 200) throw new WebApplicationException("Unterpunkt: höchstens 200 Zeichen", 400);
            String tag = trim(t.tag());
            if (tag.length() > 24) throw new WebApplicationException("Bereich eines Unterpunkts: höchstens 24 Zeichen", 400);
            tasks.add(new Task(tt, t.done(), tag.isEmpty() ? null : tag, t.issue()));
        }
        if (tasks.size() > 40) throw new WebApplicationException("Höchstens 40 Unterpunkte", 400);
        s.setTitle(title);
        s.setStory(story.isEmpty() ? null : story);
        s.setArea(area.isEmpty() ? null : area);
        setLane(s, lane(in.lane()), in.doneOn());
        s.setPriority(priority);
        s.setTarget(target.isEmpty() ? null : target);
        s.setPoints(in.points());
        s.setTasksJson(write(tasks));
        s.setTagsJson(write(tags(in.tags())));
        s.setSprint(sprint.isEmpty() ? null : sprint);
        s.setGithubIssue(in.githubIssue());
        s.setUpdatedAt(Instant.now());
    }

    /** Spalte setzen; „Erledigt“ merkt sich den Tag (doneOn, sonst der bisherige oder heute), andere Spalten löschen ihn. */
    private static void setLane(RoadmapStory s, String lane, LocalDate doneOn) {
        s.setLane(lane);
        if (!"ERLEDIGT".equals(lane)) s.setDoneOn(null);
        else if (doneOn != null) s.setDoneOn(doneOn);
        else if (s.getDoneOn() == null) s.setDoneOn(LocalDate.now(HotspotCatalog.ZONE));
    }

    private static String lane(String lane) {
        String l = lane == null ? "SPAETER" : lane;
        if (!LANES.contains(l)) throw new WebApplicationException("Spalte: JETZT, NAECHSTES, SPAETER oder ERLEDIGT", 400);
        return l;
    }

    /** Tags säubern: getrimmt, ohne Doppelte (Groß/klein egal), höchstens 12 mit je 24 Zeichen. */
    static List<String> tags(List<String> in) {
        List<String> out = new ArrayList<>();
        for (String t : in == null ? List.<String>of() : in) {
            String tt = trim(t);
            if (tt.isEmpty() || out.stream().anyMatch(o -> o.equalsIgnoreCase(tt))) continue;
            if (tt.length() > 24) throw new WebApplicationException("Tag: höchstens 24 Zeichen", 400);
            out.add(tt);
        }
        if (out.size() > 12) throw new WebApplicationException("Höchstens 12 Tags", 400);
        return out;
    }

    static String trim(String s) {
        return s == null ? "" : s.trim();
    }

    static String write(Object value) {
        try {
            return JSON.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }

    static List<String> readTags(String json) {
        try {
            return JSON.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            return List.of();
        }
    }

    private static <T> T readResource(String name, TypeReference<T> type) {
        try (InputStream in = AdminRoadmapResource.class.getResourceAsStream(name)) {
            return JSON.readValue(in, type);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(name + " nicht lesbar", e);
        }
    }

    private static List<Task> tasksOf(RoadmapStory s) {
        try {
            return JSON.readValue(s.getTasksJson(), new TypeReference<>() {});
        } catch (Exception e) {
            throw new IllegalStateException("Story " + s.getId() + " nicht lesbar", e);
        }
    }

    private static List<String> tagsOf(RoadmapStory s) {
        return readTags(s.getTagsJson());
    }

    static StoryDTO toDTO(RoadmapStory s) {
        return new StoryDTO(s.getId(), s.getRef(), s.getTitle(), s.getStory(), s.getArea(), s.getLane(), s.getPriority(), s.getTarget(),
                s.getPoints(), tasksOf(s), tagsOf(s), s.getSprint(), s.getGithubIssue(), s.getDoneOn(), s.getUpdatedAt());
    }
}
