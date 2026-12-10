package control;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import entity.PushToken;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * Schickt Push-Benachrichtigungen an Android über Firebase Cloud Messaging (HTTP v1 API).
 * Anmeldung mit dem Dienstkonto (JSON aus der Firebase-Konsole, Secret challengr-firebase):
 * selbst signiertes JWT → OAuth-Zugriffstoken bei Google → damit an FCM.
 * Ohne Dienstkonto ist Push für Android einfach aus – das Spiel läuft ganz normal.
 */
@ApplicationScoped
public class FcmClient {

    static final String SCOPE = "https://www.googleapis.com/auth/firebase.messaging";

    /** Antwort von FCM: Statuscode + Fehlercode (z. B. "UNREGISTERED") */
    public record Result(int status, String reason) {
        /** Token taugt nicht mehr (App gelöscht, Token abgelaufen) → vergessen. INVALID_ARGUMENT nicht: kann auch an der Nachricht liegen */
        public boolean tokenGone() {
            return status == 404 || "UNREGISTERED".equals(reason);
        }
    }

    /** Was aus der Dienstkonto-JSON gebraucht wird */
    record Account(String projectId, String clientEmail, PrivateKey key, String tokenUri) {}

    @ConfigProperty(name = "challengr.fcm.service-account")
    Optional<String> serviceAccountJson;

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private Account account;
    private String cachedToken;
    private Instant tokenValidUntil = Instant.EPOCH;

    public boolean isConfigured() {
        return serviceAccountJson.filter(s -> !s.isBlank()).isPresent();
    }

    /** {@code messageJson} = Inhalt von "message" ohne "token" (siehe {@link PushService#fcmMessage}) */
    public CompletableFuture<Result> send(PushToken device, String messageJson) {
        if (!isConfigured()) return CompletableFuture.completedFuture(new Result(0, "nicht eingerichtet"));
        // Über completedFuture, damit auch ein unlesbares Dienstkonto als Result endet statt als Ausnahme
        return CompletableFuture.completedFuture(null).thenCompose(x -> accessToken()).thenCompose(token -> {
            String body = "{\"message\":{\"token\":\"" + device.getToken() + "\"," + messageJson.substring(1) + "}";
            HttpRequest request = HttpRequest.newBuilder(URI.create(
                            "https://fcm.googleapis.com/v1/projects/" + account().projectId() + "/messages:send"))
                    .timeout(Duration.ofSeconds(10))
                    .header("authorization", "Bearer " + token)
                    .header("content-type", "application/json; charset=UTF-8")
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                    .build();
            return http.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                    .thenApply(r -> new Result(r.statusCode(), r.statusCode() == 200 ? null : reason(r.body())));
        }).exceptionally(e -> new Result(-1, e.getMessage()));
    }

    /** OAuth-Zugriffstoken, gilt bei Google 1 h – nach 50 min neu holen */
    private synchronized CompletableFuture<String> accessToken() {
        Instant now = Instant.now();
        if (cachedToken != null && now.isBefore(tokenValidUntil)) return CompletableFuture.completedFuture(cachedToken);
        Account a = account();
        String form = "grant_type=" + URLEncoder.encode("urn:ietf:params:oauth:grant-type:jwt-bearer", StandardCharsets.UTF_8)
                + "&assertion=" + jwt(a.clientEmail(), a.tokenUri(), a.key(), now);
        HttpRequest request = HttpRequest.newBuilder(URI.create(a.tokenUri()))
                .timeout(Duration.ofSeconds(10))
                .header("content-type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form))
                .build();
        return http.sendAsync(request, HttpResponse.BodyHandlers.ofString()).thenApply(r -> {
            JsonNode json = readJson(r.body());
            if (r.statusCode() != 200 || !json.hasNonNull("access_token")) {
                throw new IllegalStateException("Google-Anmeldung fehlgeschlagen: " + r.statusCode() + " " + json.path("error").asText());
            }
            synchronized (this) {
                cachedToken = json.get("access_token").asText();
                tokenValidUntil = now.plus(Duration.ofMinutes(50));
            }
            return cachedToken;
        });
    }

    private synchronized Account account() {
        if (account == null) account = parseAccount(serviceAccountJson.orElseThrow());
        return account;
    }

    static Account parseAccount(String json) {
        JsonNode node = readJson(json);
        String pem = node.path("private_key").asText()
                .replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replaceAll("\\s", "");
        try {
            PrivateKey key = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(pem)));
            return new Account(node.path("project_id").asText(), node.path("client_email").asText(), key,
                    node.path("token_uri").asText("https://oauth2.googleapis.com/token"));
        } catch (Exception e) {
            throw new IllegalStateException("Firebase-Dienstkonto unlesbar", e);
        }
    }

    /** Anmelde-JWT für Google: RS256, iss = Dienstkonto, aud = Token-Adresse, 1 h gültig */
    public static String jwt(String clientEmail, String tokenUri, PrivateKey key, Instant now) {
        Base64.Encoder b64 = Base64.getUrlEncoder().withoutPadding();
        String header = "{\"alg\":\"RS256\",\"typ\":\"JWT\"}";
        String payload = "{\"iss\":\"" + clientEmail + "\",\"scope\":\"" + SCOPE + "\",\"aud\":\"" + tokenUri
                + "\",\"iat\":" + now.getEpochSecond() + ",\"exp\":" + now.plus(Duration.ofHours(1)).getEpochSecond() + "}";
        String signingInput = b64.encodeToString(header.getBytes(StandardCharsets.UTF_8)) + "."
                + b64.encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        try {
            Signature signature = Signature.getInstance("SHA256withRSA");
            signature.initSign(key);
            signature.update(signingInput.getBytes(StandardCharsets.UTF_8));
            return signingInput + "." + b64.encodeToString(signature.sign());
        } catch (Exception e) {
            throw new IllegalStateException("Google-Anmeldung konnte nicht signiert werden", e);
        }
    }

    /** FCM-Fehler: {"error":{"status":"NOT_FOUND","details":[{"errorCode":"UNREGISTERED"}]}} */
    public static String reason(String body) {
        JsonNode error = readJson(body).path("error");
        for (JsonNode detail : error.path("details")) {
            if (detail.hasNonNull("errorCode")) return detail.get("errorCode").asText();
        }
        return error.path("status").asText(null);
    }

    private static JsonNode readJson(String s) {
        try {
            return new ObjectMapper().readTree(s == null || s.isBlank() ? "{}" : s);
        } catch (Exception e) {
            return new ObjectMapper().createObjectNode();
        }
    }
}
