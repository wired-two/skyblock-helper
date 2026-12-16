package dev.skyblockhelper.data;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/** Kleiner HTTP-Helfer fuer die oeffentlichen (schluessellosen) Hypixel-Endpunkte. */
public final class Http {
    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private Http() {}

    private static HttpRequest request(String url, int timeoutSeconds) {
        return HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .header("User-Agent", "SkyblockHelper-Mod/1.0")
                .GET().build();
    }

    public static JsonObject getJson(String url) throws IOException, InterruptedException {
        HttpResponse<String> res = CLIENT.send(request(url, 30), HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 200) {
            throw new IOException("HTTP " + res.statusCode() + " fuer " + url);
        }
        return JsonParser.parseString(res.body()).getAsJsonObject();
    }

    public static InputStream getStream(String url, int timeoutSeconds) throws IOException, InterruptedException {
        HttpResponse<InputStream> res = CLIENT.send(request(url, timeoutSeconds), HttpResponse.BodyHandlers.ofInputStream());
        if (res.statusCode() != 200) {
            res.body().close();
            throw new IOException("HTTP " + res.statusCode() + " fuer " + url);
        }
        return res.body();
    }
}
