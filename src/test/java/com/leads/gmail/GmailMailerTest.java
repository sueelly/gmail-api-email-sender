package com.leads.gmail;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

public class GmailMailerTest {
  @Test
  void createsUtf8MimeMessage() {
    EmailMessage message = new EmailMessage(
        List.of("lead@example.com"),
        List.of(),
        List.of(),
        "sender@example.com",
        "안녕하세요",
        "화장품 브랜드 제휴 문의드립니다.",
        null,
        null,
        Map.of());

    String mime = GmailMailer.createMimeMessage(message);
    assertTrue(mime.contains("From: sender@example.com"));
    assertTrue(mime.contains("To: lead@example.com"));
    assertTrue(mime.contains("Subject: =?UTF-8?B?"));
    assertTrue(mime.contains("Content-Type: text/plain; charset=\"UTF-8\""));
    assertTrue(mime.contains("Content-Transfer-Encoding: base64"));
  }

  @Test
  void createsBase64UrlRawMessage() {
    EmailMessage message = new EmailMessage(
        List.of("lead@example.com"),
        List.of(),
        List.of(),
        "sender@example.com",
        "Hello",
        "Body",
        null,
        null,
        Map.of());

    String raw = GmailMailer.createRawMessage(message);
    assertFalse(raw.contains("+"));
    assertFalse(raw.contains("/"));
    assertFalse(raw.contains("="));
  }

  @Test
  void rejectsHeaderInjection() {
    EmailMessage message = new EmailMessage(
        List.of("lead@example.com"),
        List.of(),
        List.of(),
        "sender@example.com",
        "Hello\r\nBcc: injected@example.com",
        "Body",
        null,
        null,
        Map.of());

    IllegalArgumentException error =
        assertThrows(IllegalArgumentException.class, () -> GmailMailer.createMimeMessage(message));
    assertTrue(error.getMessage().contains("line breaks"));
  }

  @Test
  void loadsTemplateBatch() throws Exception {
    List<EmailMessage> messages = BatchEmailLoader.load(Path.of("examples/campaign.json"));
    assertEquals(3, messages.size());
    assertEquals(List.of("buyer@example.com"), messages.get(0).to());
    assertTrue(messages.get(0).subject().contains("Glow Lab"));
    assertTrue(messages.get(1).text().contains("Pure Skin"));
    assertTrue(messages.get(2).subject().contains("Lumiere Beauty"));
  }

  @Test
  void parsesJsonEscapes() {
    Map<String, Object> parsed = SimpleJson.asObject(SimpleJson.parse("{\"text\":\"hello\\nworld\",\"n\":3}"));
    assertEquals("hello\nworld", parsed.get("text"));
    assertEquals(Long.valueOf(3), parsed.get("n"));
  }

  @Test
  void rendersRecipientArrays() throws Exception {
    String json = """
        [
          {
            "defaults": {
              "subject": "Hello {{brand}}",
              "text": "Body"
            },
            "recipients": [
              {
                "to": ["{{email}}", "ops@example.com"],
                "variables": {
                  "brand": "Serum Co",
                  "email": "lead@example.com"
                }
              }
            ]
          }
        ]
        """;

    Path temp = Files.createTempFile("campaign", ".json");
    Files.writeString(temp, json);

    List<EmailMessage> messages = BatchEmailLoader.load(temp);
    assertEquals(1, messages.size());
    assertEquals(List.of("lead@example.com", "ops@example.com"), messages.get(0).to());
    assertTrue(messages.get(0).subject().contains("Serum Co"));
  }
}
