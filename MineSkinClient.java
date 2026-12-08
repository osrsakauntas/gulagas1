package lt.gulagas.tasks;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class MineSkinClient {
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15)).build();
    private static final Pattern TEXTURE_VALUE = Pattern.compile("\\\"value\\\"\\s*:\\s*\\\"([A-Za-z0-9+/=_-]+)\\\"");
    private static final Pattern TEXTURE_SIGNATURE = Pattern.compile("\\\"signature\\\"\\s*:\\s*\\\"([A-Za-z0-9+/=_-]+)\\\"");
    private static final Pattern TEXTURE_URL = Pattern.compile("\\\"url\\\"\\s*:\\s*\\\"(https?://[^\\\"]+)\\\"");
    private static final Pattern MODEL = Pattern.compile("\\\"model\\\"\\s*:\\s*\\\"(slim|classic)\\\"", Pattern.CASE_INSENSITIVE);

    private MineSkinClient() {
    }

    static GeneratedSkin upload(byte[] image, String endpoint, String apiKey) throws Exception {
        String boundary = "KodariSkin" + Long.toHexString(System.nanoTime());
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(("--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"file\"; filename=\"skin.png\"\r\n"
                + "Content-Type: image/png\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(image);
        body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(endpoint))
                .timeout(Duration.ofSeconds(60))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .header("User-Agent", "SkinOutfitSwapper/1.0")
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()));
        if (apiKey != null && !apiKey.isBlank()) request.header("Authorization", "Bearer " + apiKey.trim());
        HttpResponse<String> response = HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IOException("MineSkin atsakė HTTP " + response.statusCode() + ": " + response.body());
        }
        Matcher value = TEXTURE_VALUE.matcher(response.body());
        if (!value.find()) throw new IOException("MineSkin atsakyme nerasta tekstūros reikšmė.");
        Matcher signature = TEXTURE_SIGNATURE.matcher(response.body());
        if (!signature.find()) throw new IOException("MineSkin atsakyme nerastas tekstūros parašas.");
        String encoded = value.group(1);
        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(encoded);
        } catch (IllegalArgumentException exception) {
            decoded = Base64.getUrlDecoder().decode(encoded);
        }
        String data = new String(decoded, StandardCharsets.UTF_8);
        Matcher url = TEXTURE_URL.matcher(data);
        if (!url.find()) throw new IOException("MineSkin tekstūroje nerasta odos nuoroda.");
        Matcher model = MODEL.matcher(data);
        return new GeneratedSkin(url.group(1), model.find() ? model.group(1).toUpperCase(Locale.ROOT) : "CLASSIC",
                encoded, signature.group(1));
    }

    record GeneratedSkin(String skinUrl, String model, String textureValue, String signature) {
    }
}