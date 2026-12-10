package control;

import entity.ChallengeCategory;
import entity.Challenges;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Englische Quiz-Fragen aus quiz-questions-en.txt: vollständig, Antworten passen zur Reihenfolge in der DB. */
class QuizTranslationsTest {

    private final List<QuizQuestionSync.Question> questions = QuizQuestionSync.parse(QuizQuestionSync.readFile());
    private final Map<String, QuizTranslations.English> english =
            QuizTranslations.parse(QuizQuestionSync.readFile(), QuizTranslations.readFile());

    @Test
    void almostAllQuestionsAreTranslatedAndTheCorrectAnswerStaysCorrect() {
        int translated = 0;
        for (var q : questions) {
            Challenges c = QuizQuestionSync.toChallenge(q, new ChallengeCategory());
            QuizTranslations.Localized en = QuizTranslations.english(c);
            if (en == null) continue;
            translated++;
            assertNotEquals(q.text(), en.text(), "nicht übersetzt: " + q.text());
            assertEquals(4, new HashSet<>(en.choices()).size(), "englische Antworten nicht verschieden: " + en.text());
            String correct = english.get(q.text()).answers().get(q.correct());
            assertEquals(correct, en.choices().get(c.getCorrectIndex()), "richtige Antwort verrutscht: " + en.text());
        }
        // Nur „Wofür steht die Abkürzung „KI“?“ bleibt deutsch
        assertTrue(translated >= questions.size() - 1, "nur " + translated + " von " + questions.size() + " übersetzt");
    }

    @Test
    void rephrasedInDashboardStillEnglishButChangedAnswersStayGerman() {
        var q = questions.stream().filter(x -> english.containsKey(x.text())).findFirst().orElseThrow();
        Challenges c = QuizQuestionSync.toChallenge(q, new ChallengeCategory());
        c.setOriginalText(c.getText());
        c.setText(c.getText() + " (neu formuliert)");
        assertNotNull(QuizTranslations.english(c), "über den ursprünglichen Text gefunden");

        c.setOptionA(c.getOptionA() + " geändert");
        assertNull(QuizTranslations.english(c), "geänderte Antwort → ganze Frage deutsch");
    }

    @Test
    void parserRejectsBrokenLines() {
        assertThrows(IllegalStateException.class,
                () -> QuizTranslations.parse("", "Frage? | Question? | a | b | c"));
        assertEquals(0, QuizTranslations.parse("", "# Kommentar\n\n").size());
    }
}
