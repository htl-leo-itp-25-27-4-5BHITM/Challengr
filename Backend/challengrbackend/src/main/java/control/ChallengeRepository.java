package control;

import entity.Challenges;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;

import java.util.List;

@ApplicationScoped
public class ChallengeRepository {

    @Inject
    EntityManager em;

    public List<Challenges> getAllChallenges() {
        var query = em.createQuery("SELECT c FROM Challenges c", Challenges.class);
        return query.getResultList();
    }

    /**
     * Vorübergehend abgeschaltete Challenges (Textanfang): tauchen weder in der Auswahl noch in der Liga auf.
     * Foto-Beweis: der Farbvergleich der Kamera ist noch nicht zuverlässig.
     * Check-In-Spot: schickt Spieler zu einem zufälligen Punkt (Straße, Privatgrund).
     * High-Five mit Fremden, peinliche Story: nichts für minderjährige Spieler.
     */
    static final List<String> DISABLED_PREFIXES = List.of("Foto-Beweis", "Check-In-Spot",
            "Wer traut sich, eine fremde Person nach einem High-Five",
            "Wer traut sich, eine peinliche Story");

    /** Nur im Friendly wählbar, nicht in der Liga und nicht beim Üben: niemand soll für Trophäen losrennen müssen. */
    static final List<String> FRIENDLY_ONLY_PREFIXES = List.of("Sprint-Challenge");

    public static boolean isFriendlyOnly(Challenges challenge) {
        String text = challenge.getText();
        return text != null && FRIENDLY_ONLY_PREFIXES.stream().anyMatch(text::startsWith);
    }

    /** Mutproben gibt es nur unter Freunden: niemand soll sich von Fremden zu etwas anstacheln lassen. */
    public static final String FRIENDS_ONLY_CATEGORY = "Mutprobe";

    public static boolean isFriendsOnly(Challenges challenge) {
        return challenge.getChallengeCategory() != null
                && FRIENDS_ONLY_CATEGORY.equalsIgnoreCase(challenge.getChallengeCategory().getName());
    }

    public static boolean isDisabled(Challenges challenge) {
        String text = challenge.getText();
        return text != null && DISABLED_PREFIXES.stream().anyMatch(text::startsWith);
    }

    public List<Challenges> findChallengesByKat(String kategorie) {
        var query = em.createQuery(
                "SELECT c FROM Challenges c WHERE c.challengeCategory.name = :categorie",
                Challenges.class
        );
        query.setParameter("categorie", kategorie);
        return query.getResultList().stream().filter(c -> !isDisabled(c) && c.isActive()).toList();
    }

    public Challenges findById(Long id) {
        return em.find(Challenges.class, id);
    }

    public long count() {
        return em.createQuery("SELECT COUNT(c) FROM Challenges c", Long.class).getSingleResult();
    }

    @Transactional
    public Challenges create(Challenges challenge) {
        if (challenge == null) {
            throw new IllegalArgumentException("challenge must not be null");
        }

        em.persist(challenge);
        return challenge;
    }
}
