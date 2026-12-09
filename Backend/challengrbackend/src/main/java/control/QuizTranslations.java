package control;

import entity.Challenges;
import org.jboss.logging.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Englische Quiz-Fragen aus {@code quiz-questions-en.txt}. In der Datenbank bleiben die Fragen deutsch;
 * übersetzt wird erst beim Verschicken an Spieler mit englischer App (WebSocket {@code ?lang=en}).
 * Zugeordnet wird über den deutschen Fragetext (oder den ursprünglichen, wenn die Frage im Dashboard umformuliert
 * wurde) und die deutschen Antworten. Passt eine Antwort nicht (im Dashboard geändert), bleibt die Frage deutsch.
 */
public final class QuizTranslations {

    private static final Logger LOG = Logger.getLogger(QuizTranslations.class);
    static final String FILE = "quiz-questions-en.txt";

    /** Englische Frage; Antworten nach deutscher Antwort. */
    record English(String text, Map<String, String> answers) {}

    public record Localized(String text, List<String> choices) {}

    private static final Map<String, English> BY_GERMAN = parse(QuizQuestionSync.readFile(), readFile());

    private QuizTranslations() {}

    /** @return Frage und Antworten (Reihenfolge wie in der Datenbank) auf Englisch, oder null → deutsch lassen */
    public static Localized english(Challenges c) {
        English e = BY_GERMAN.get(c.getText());
        if (e == null && c.getOriginalText() != null) e = BY_GERMAN.get(c.getOriginalText());
        if (e == null) return null;
        List<String> choices = new ArrayList<>();
        for (String german : Arrays.asList(c.getOptionA(), c.getOptionB(), c.getOptionC(), c.getOptionD())) {
            String english = e.answers().get(german);
            if (english == null) return null;
            choices.add(english);
        }
        return new Localized(e.text(), choices);
    }

    /**
     * Eine Frage pro Zeile: {@code deutsche Frage | englische Frage | richtig | falsch | falsch | falsch},
     * Antworten in derselben Reihenfolge wie in {@code quiz-questions.txt}; # = Kommentar.
     */
    static Map<String, English> parse(String germanFile, String englishFile) {
        Map<String, QuizQuestionSync.Question> german = new HashMap<>();
        for (QuizQuestionSync.Question q : QuizQuestionSync.parse(germanFile)) german.put(q.text(), q);
        Map<String, English> result = new HashMap<>();
        for (String line : englishFile.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue;
            List<String> p = Arrays.stream(trimmed.split("\\|")).map(String::trim).toList();
            if (p.size() != 6) {
                throw new IllegalStateException(FILE + ": erwartet 6 Teile, gefunden " + p.size() + " in: " + trimmed);
            }
            QuizQuestionSync.Question q = german.get(p.get(0));
            if (q == null) {
                LOG.warn(FILE + ": deutsche Frage nicht in " + QuizQuestionSync.FILE + ": " + p.get(0));
                continue;
            }
            List<String> germanAnswers = new ArrayList<>(List.of(q.correct()));
            germanAnswers.addAll(q.wrong());
            Map<String, String> answers = new HashMap<>();
            for (int i = 0; i < 4; i++) answers.put(germanAnswers.get(i), p.get(i + 2));
            result.put(q.text(), new English(p.get(1), answers));
        }
        return result;
    }

    static String readFile() {
        try (InputStream in = QuizTranslations.class.getClassLoader().getResourceAsStream(FILE)) {
            if (in == null) throw new IllegalStateException(FILE + " fehlt");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(FILE + " nicht lesbar", e);
        }
    }
}
