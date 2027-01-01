package nie.translator.rtranslator.voice_translation.online;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;

import org.junit.Test;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.cert.Certificate;
import javax.net.ssl.HttpsURLConnection;
import static org.junit.Assert.*;

public class ChatTranslationTest {
    private static final String URL_STRING = "https://example.invalid/v1/chat/completions";
    private final ChatTranslation chat = new ChatTranslation(URL_STRING, "mock", "test-token");

    static class Fake extends HttpsURLConnection {
        final ByteArrayOutputStream data = new ByteArrayOutputStream();
        int status = 200;
        boolean released;
        Fake() throws IOException { super(new URL(URL_STRING)); }
        public void disconnect() { released = true; }
        public boolean usingProxy() { return false; }
        public void connect() {}
        public String getCipherSuite() { return ""; }
        public Certificate[] getLocalCertificates() { return null; }
        public Certificate[] getServerCertificates() { return null; }
        public OutputStream getOutputStream() { return data; }
        public int getResponseCode() { return status; }
        public InputStream getInputStream() {
            String json = "{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"سلام\"}}]}";
            return new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8));
        }
    }

    @Test public void transportsOnlyCurrentTextAndLanguageTags() throws Exception {
        for (String tag : new String[]{"fa-IR", "en-GB", "ja-JP", "ko-KR", "ar-IQ", "zh-Hant-HK"}) {
            for (String other : new String[]{"fa-IR", "en-US"}) {
                for (String[] pair : new String[][]{{tag, other}, {other, tag}}) {
                    Fake fake = new Fake();
                    String input = "سلام \"東京\"\n42";
                    assertEquals("سلام", chat.send(fake, chat.request(input, pair[0], pair[1])));
                    String body = fake.data.toString("UTF-8");
                    assertFalse(body.contains("test-token"));
                    assertFalse(fake.getInstanceFollowRedirects());
                    assertTrue(fake.released);
                    JsonArray messages = JsonParser.parseString(body).getAsJsonObject().getAsJsonArray("messages");
                    assertEquals(2, messages.size());
                    assertEquals(input, messages.get(1).getAsJsonObject().get("content").getAsString());
                    assertTrue(messages.get(0).getAsJsonObject().get("content").getAsString()
                            .contains("from " + pair[0] + " to " + pair[1]));
                }
            }
        }
    }

    @Test public void rejectsUnsafeEndpoints() {
        for (String url : new String[]{"http://host/chat/completions", "https://user@host/chat/completions",
                URL_STRING + "?key=x", URL_STRING + "#secret", "https://host/"}) {
            try { new ChatTranslation(url, "model", "key"); fail(); }
            catch (IllegalArgumentException expected) { }
        }
    }

    @Test public void rejectsRedirectsAndErrors() throws Exception {
        for (int code : new int[]{302, 401, 429, 500}) {
            Fake fake = new Fake();
            fake.status = code;
            try { chat.send(fake, "{}"); fail(); }
            catch (IOException expected) { assertTrue(fake.released); }
        }
    }

    @Test public void skipsClosedSession() throws Exception {
        chat.close();
        Fake fake = new Fake();
        try { chat.send(fake, "private"); fail(); }
        catch (IOException expected) { assertEquals(0, fake.data.size()); }
    }

    @Test public void rejectsPartialAndInvalidResults() {
        for (String json : new String[]{"", "{}", "{\"choices\":[]}",
                "{\"choices\":[{\"finish_reason\":\"length\",\"message\":{\"content\":\"part\"}}]}"}) {
            try { ChatTranslation.parse(json); fail(); }
            catch (IOException expected) { }
        }
    }
}
