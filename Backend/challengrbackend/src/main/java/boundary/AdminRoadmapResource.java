package boundary;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import entity.RoadmapStory;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;

import java.io.InputStream;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Roadmap im Dashboard: User Stories mit Unterpunkten, eingeteilt in Jetzt / Als Nächstes / Später / Erledigt.
 * Nur Planung fürs Team – die App sieht davon nichts.
 */
@Path("/api/admin/roadmap")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed("admin")
public class AdminRoadmapResource {

    static final List<String> LANES = List.of("JETZT", "NAECHSTES", "SPAETER", "ERLEDIGT");
    static final List<String> PRIORITIES = List.of("MUSS", "SOLL", "KANN");

    private static final ObjectMapper JSON = new ObjectMapper();

    public record Task(String title, boolean done) {}

    public record StoryInput(String title, String story, String area, String lane, String priority, String target,
                             int points, List<Task> tasks) {}

    public record StoryDTO(long id, String title, String story, String area, String lane, String priority, String target,
                           int points, List<Task> tasks, Instant updatedAt) {}

    public record LaneInput(String lane) {}

    public record DoneInput(boolean done) {}

    @Inject
    EntityManager em;

    /** Alle Stories: nach Spalte, darin MUSS vor SOLL vor KANN, dann älteste zuerst. */
    @GET
    public List<StoryDTO> list() {
        return em.createQuery("SELECT s FROM RoadmapStory s", RoadmapStory.class).getResultStream()
                .sorted(Comparator.comparingInt((RoadmapStory s) -> LANES.indexOf(s.getLane()))
                        .thenComparingInt(s -> PRIORITIES.indexOf(s.getPriority()))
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
        s.setLane(lane(in == null ? null : in.lane()));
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
        tasks.set(index, new Task(tasks.get(index).title(), in != null && in.done()));
        s.setTasksJson(write(tasks));
        s.setUpdatedAt(Instant.now());
        return toDTO(s);
    }

    @DELETE
    @Path("/{id}")
    @Transactional
    public void delete(@PathParam("id") long id) {
        em.remove(find(id));
    }

    /** Startpaket (roadmap-start.json, aus dem Projektstand) – nur solange die Roadmap leer ist. */
    @POST
    @Path("/start")
    @Consumes(MediaType.WILDCARD)
    @Transactional
    public List<StoryDTO> loadStarterPack() {
        long n = em.createQuery("SELECT COUNT(s) FROM RoadmapStory s", Long.class).getSingleResult();
        if (n > 0) throw new WebApplicationException("Die Roadmap ist nicht leer", 409);
        try (InputStream in = getClass().getResourceAsStream("/roadmap-start.json")) {
            List<StoryInput> stories = JSON.readValue(in, new TypeReference<>() {});
            for (StoryInput story : stories) create(story);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("roadmap-start.json nicht lesbar", e);
        }
        return list();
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
        String priority = in.priority() == null ? "SOLL" : in.priority();
        if (!PRIORITIES.contains(priority)) throw new WebApplicationException("Priorität: MUSS, SOLL oder KANN", 400);
        if (in.points() < 0 || in.points() > 100) throw new WebApplicationException("Story Points: 0–100", 400);
        List<Task> tasks = new ArrayList<>();
        for (Task t : in.tasks() == null ? List.<Task>of() : in.tasks()) {
            String tt = trim(t.title());
            if (tt.isEmpty()) continue;
            if (tt.length() > 200) throw new WebApplicationException("Unterpunkt: höchstens 200 Zeichen", 400);
            tasks.add(new Task(tt, t.done()));
        }
        if (tasks.size() > 30) throw new WebApplicationException("Höchstens 30 Unterpunkte", 400);
        s.setTitle(title);
        s.setStory(story.isEmpty() ? null : story);
        s.setArea(area.isEmpty() ? null : area);
        s.setLane(lane(in.lane()));
        s.setPriority(priority);
        s.setTarget(target.isEmpty() ? null : target);
        s.setPoints(in.points());
        s.setTasksJson(write(tasks));
        s.setUpdatedAt(Instant.now());
    }

    private static String lane(String lane) {
        String l = lane == null ? "SPAETER" : lane;
        if (!LANES.contains(l)) throw new WebApplicationException("Spalte: JETZT, NAECHSTES, SPAETER oder ERLEDIGT", 400);
        return l;
    }

    private static String trim(String s) {
        return s == null ? "" : s.trim();
    }

    private static String write(List<Task> tasks) {
        try {
            return JSON.writeValueAsString(tasks);
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }

    private static List<Task> tasksOf(RoadmapStory s) {
        try {
            return JSON.readValue(s.getTasksJson(), new TypeReference<>() {});
        } catch (Exception e) {
            throw new IllegalStateException("Story " + s.getId() + " nicht lesbar", e);
        }
    }

    static StoryDTO toDTO(RoadmapStory s) {
        return new StoryDTO(s.getId(), s.getTitle(), s.getStory(), s.getArea(), s.getLane(), s.getPriority(), s.getTarget(),
                s.getPoints(), tasksOf(s), s.getUpdatedAt());
    }
}
