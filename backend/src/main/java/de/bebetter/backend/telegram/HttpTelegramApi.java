package de.bebetter.backend.telegram;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** Telegram Bot API über HTTPS (https://core.telegram.org/bots/api). */
public class HttpTelegramApi implements TelegramApi {

    /** Telegram-Fotos sind höchstens einige MB; größere Dateien lehnt der Ernährungsdienst ohnehin ab. */
    static final int MAX_DOWNLOAD_BYTES = 7 * 1024 * 1024;

    private final RestClient api;
    private final RestClient files;

    public HttpTelegramApi(RestClient.Builder builder, String token) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10_000);
        factory.setReadTimeout(40_000);   // länger als das Long-Polling-Timeout (25 s)
        this.api = builder.clone().requestFactory(factory).baseUrl("https://api.telegram.org/bot" + token).build();
        this.files = builder.clone().requestFactory(factory).baseUrl("https://api.telegram.org/file/bot" + token).build();
    }

    @Override
    public List<TelegramUpdate> updates(long offset, int timeoutSeconds) {
        JsonNode body = call("getUpdates", Map.of("offset", offset, "timeout", timeoutSeconds,
                "allowed_updates", List.of("message", "callback_query")));
        List<TelegramUpdate> out = new ArrayList<>();
        for (JsonNode u : body.path("result")) out.add(parse(u));
        return out;
    }

    static TelegramUpdate parse(JsonNode u) {
        long id = u.path("update_id").asLong();
        JsonNode callback = u.path("callback_query");
        if (!callback.isMissingNode()) {
            JsonNode chat = callback.path("message").path("chat");
            return new TelegramUpdate(id, chat.path("id").asLong(), chat.path("type").asText(null),
                    callback.path("from").path("language_code").asText(null), null, null,
                    callback.path("id").asText(null), callback.path("data").asText(null));
        }
        JsonNode m = u.path("message");
        JsonNode photos = m.path("photo");
        String photo = photos.isArray() && !photos.isEmpty()
                ? photos.get(photos.size() - 1).path("file_id").asText(null) : null;
        String text = m.hasNonNull("text") ? m.get("text").asText() : m.path("caption").asText(null);
        return new TelegramUpdate(id, m.path("chat").path("id").asLong(), m.path("chat").path("type").asText(null),
                m.path("from").path("language_code").asText(null), text, photo, null, null);
    }

    @Override
    public void send(long chatId, String text, List<Button> buttons) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("chat_id", chatId);
        body.put("text", text);
        body.put("link_preview_options", Map.of("is_disabled", true));
        if (!buttons.isEmpty()) {
            body.put("reply_markup", Map.of("inline_keyboard", List.of(buttons.stream()
                    .map(b -> Map.of("text", b.text(), "callback_data", b.data())).toList())));
        }
        call("sendMessage", body);
    }

    @Override
    public void answerCallback(String callbackId) {
        call("answerCallbackQuery", Map.of("callback_query_id", callbackId));
    }

    @Override
    public byte[] download(String fileId) {
        JsonNode file = call("getFile", Map.of("file_id", fileId)).path("result");
        if (file.path("file_size").asLong() > MAX_DOWNLOAD_BYTES) throw new IllegalStateException("Photo too large");
        return files.get().uri("/" + file.path("file_path").asText()).retrieve().body(byte[].class);
    }

    @Override
    public void setCommands(List<String[]> commands, String languageCode) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("commands", commands.stream().map(c -> Map.of("command", c[0], "description", c[1])).toList());
        if (languageCode != null) body.put("language_code", languageCode);
        call("setMyCommands", body);
    }

    private JsonNode call(String method, Map<String, ?> body) {
        return api.post().uri("/" + method).contentType(MediaType.APPLICATION_JSON).body(body)
                .retrieve().body(JsonNode.class);
    }
}
