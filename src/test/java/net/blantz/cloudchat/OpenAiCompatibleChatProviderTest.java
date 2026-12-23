/*
 * Copyright (C) 2026 Brian Lantz
 *
 * This library is free software: you can redistribute it and/or modify it under
 * the terms of the GNU Lesser General Public License as published by the Free
 * Software Foundation, either version 3 of the License, or (at your option) any
 * later version.
 *
 * This library is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS
 * FOR A PARTICULAR PURPOSE. See the GNU Lesser General Public License for more
 * details.
 *
 * You should have received a copy of the GNU Lesser General Public License along
 * with this library. If not, see <https://www.gnu.org/licenses/>.
 */
package net.blantz.cloudchat;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static net.blantz.cloudchat.TestNet.LOOPBACK;
import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import java.net.ConnectException;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("OpenAiCompatibleChatProvider")
class OpenAiCompatibleChatProviderTest {

  private static final String PATH = "/v1/chat/completions";

  private WireMockServer wireMock;
  private String url;
  private final CloudHttp http = new CloudHttp(new ObjectMapper());

  @BeforeEach
  void setUp() {
    wireMock =
        new WireMockServer(WireMockConfiguration.options().dynamicPort().bindAddress(LOOPBACK));
    wireMock.start();
    url = "http://" + LOOPBACK + ":" + wireMock.port() + PATH;
  }

  @AfterEach
  void tearDown() {
    wireMock.stop();
  }

  private OpenAiCompatibleChatProvider provider(String apiKey, Duration timeout) {
    return new OpenAiCompatibleChatProvider("Test API", url, apiKey, timeout, http);
  }

  private static String completion(String content, String finishReason) {
    return "{\"choices\":[{\"message\":{\"content\":"
        + new ObjectMapper().valueToTree(content)
        + "},\"finish_reason\":\""
        + finishReason
        + "\"}]}";
  }

  @Test
  @DisplayName("success: sends system, history, user, options and bearer auth; strips the answer")
  void success() {
    wireMock.stubFor(post(urlEqualTo(PATH)).willReturn(okJson(completion("  hi  ", "stop"))));
    CloudChatRequest request =
        CloudChatRequest.of(
                "m1", "be brief", List.of(ChatTurn.user("q1"), ChatTurn.assistant("a1")), "q2")
            .withMaxTokens(64)
            .withTemperature(0.2)
            .withExtra("reasoning_effort", "none");

    CloudChatResponse response = provider("k", Duration.ofSeconds(5)).send(request);

    assertEquals(new CloudChatResponse("hi", "stop"), response);
    wireMock.verify(
        postRequestedFor(urlEqualTo(PATH))
            .withHeader("Authorization", equalTo("Bearer k"))
            .withHeader("Content-Type", equalTo("application/json"))
            .withRequestBody(matchingJsonPath("$.model", equalTo("m1")))
            .withRequestBody(matchingJsonPath("$.max_tokens", equalTo("64")))
            .withRequestBody(matchingJsonPath("$.temperature", equalTo("0.2")))
            .withRequestBody(matchingJsonPath("$.reasoning_effort", equalTo("none")))
            .withRequestBody(matchingJsonPath("$.messages.length()", equalTo("4")))
            .withRequestBody(matchingJsonPath("$.messages[0].role", equalTo("system")))
            .withRequestBody(matchingJsonPath("$.messages[1].content", equalTo("q1")))
            .withRequestBody(matchingJsonPath("$.messages[2].role", equalTo("assistant")))
            .withRequestBody(matchingJsonPath("$.messages[3].content", equalTo("q2"))));
  }

  @Test
  @DisplayName("no key and no options: no Authorization header, no system turn, no optional fields")
  void minimalRequest() {
    wireMock.stubFor(post(urlEqualTo(PATH)).willReturn(okJson(completion("ok", "stop"))));

    assertEquals(
        "ok",
        provider(null, Duration.ofSeconds(5)).answer(CloudChatRequest.of("m", null, null, "q")));
    wireMock.verify(
        postRequestedFor(urlEqualTo(PATH))
            .withoutHeader("Authorization")
            .withRequestBody(notContaining("max_tokens"))
            .withRequestBody(notContaining("temperature"))
            .withRequestBody(matchingJsonPath("$.messages.length()", equalTo("1"))));
  }

  @Test
  @DisplayName("images go into a multimodal user content array")
  void images() {
    wireMock.stubFor(post(urlEqualTo(PATH)).willReturn(okJson(completion("seen", "stop"))));

    provider(null, Duration.ofSeconds(5))
        .send(
            CloudChatRequest.of("vision", null, List.of(), "read this")
                .withImages(List.of("data:image/jpeg;base64,AAA")));

    wireMock.verify(
        postRequestedFor(urlEqualTo(PATH))
            .withRequestBody(
                matchingJsonPath("$.messages[0].content[0].text", equalTo("read this")))
            .withRequestBody(
                matchingJsonPath(
                    "$.messages[0].content[1].image_url.url",
                    equalTo("data:image/jpeg;base64,AAA"))));
  }

  @Test
  @DisplayName("HTTP error: status and the provider's error message, never the raw body")
  void httpError() {
    wireMock.stubFor(
        post(urlEqualTo(PATH))
            .willReturn(
                aResponse()
                    .withStatus(429)
                    .withBody(
                        "{\"error\":{\"message\":\"Rate limit\\n reached\",\"type\":\"rate\"},"
                            + "\"echo\":\"secret-prompt\"}")));

    CloudChatException ex =
        assertThrows(
            CloudChatException.class,
            () ->
                provider("k", Duration.ofSeconds(5))
                    .send(CloudChatRequest.of("m", null, null, "q")));

    assertEquals("Test API error (HTTP 429: Rate limit reached)", ex.getMessage());
    assertEquals(429, ex.status());
  }

  @Test
  @DisplayName("HTTP error with a non-JSON body reports only the status")
  void httpErrorHtmlBody() {
    wireMock.stubFor(
        post(urlEqualTo(PATH))
            .willReturn(aResponse().withStatus(502).withBody("<html>stack trace here</html>")));

    CloudChatException ex =
        assertThrows(
            CloudChatException.class,
            () ->
                provider("k", Duration.ofSeconds(5))
                    .send(CloudChatRequest.of("m", null, null, "q")));

    assertEquals("Test API error (HTTP 502)", ex.getMessage());
  }

  @Test
  @DisplayName("timeout: a 'timed out' error whose cause is the HttpTimeoutException")
  void timeout() {
    wireMock.stubFor(
        post(urlEqualTo(PATH)).willReturn(okJson(completion("late", "stop")).withFixedDelay(2000)));

    CloudChatException ex =
        assertThrows(
            CloudChatException.class,
            () ->
                provider("k", Duration.ofMillis(300))
                    .send(CloudChatRequest.of("m", null, null, "q")));

    assertEquals("Test API error (timed out after 300ms)", ex.getMessage());
    assertInstanceOf(HttpTimeoutException.class, ex.getCause());
    assertEquals(0, ex.status());
  }

  @Test
  @DisplayName("malformed 200 body is an error")
  void malformedBody() {
    wireMock.stubFor(post(urlEqualTo(PATH)).willReturn(okJson("{not json")));

    CloudChatException ex =
        assertThrows(
            CloudChatException.class,
            () ->
                provider("k", Duration.ofSeconds(5))
                    .send(CloudChatRequest.of("m", null, null, "q")));

    assertEquals("Test API error (malformed response body)", ex.getMessage());
  }

  @Test
  @DisplayName("empty answer: send returns it, answer throws with the finish_reason")
  void emptyAnswer() {
    wireMock.stubFor(post(urlEqualTo(PATH)).willReturn(okJson(completion("", "length"))));
    OpenAiCompatibleChatProvider p = provider("k", Duration.ofSeconds(5));
    CloudChatRequest request = CloudChatRequest.of("m", null, null, "q");

    assertEquals("", p.send(request).text());
    CloudChatException ex = assertThrows(CloudChatException.class, () -> p.answer(request));
    assertEquals(
        "Test API response contained no answer text (stop_reason=length)", ex.getMessage());
  }

  @Test
  @DisplayName("a body without choices yields an empty answer with an unknown stop reason")
  void noChoices() {
    wireMock.stubFor(post(urlEqualTo(PATH)).willReturn(okJson("{}")));

    assertEquals(
        new CloudChatResponse("", "unknown"),
        provider("k", Duration.ofSeconds(5)).send(CloudChatRequest.of("m", null, null, "q")));
  }

  @Test
  @DisplayName("unreachable endpoint: a 'connection failed' error with the cause kept")
  void connectionFailed() {
    wireMock.stop();

    CloudChatException ex =
        assertThrows(
            CloudChatException.class,
            () ->
                provider("k", Duration.ofSeconds(5))
                    .send(CloudChatRequest.of("m", null, null, "q")));

    assertTrue(ex.getMessage().startsWith("Test API error (connection failed"), ex.getMessage());
    assertInstanceOf(ConnectException.class, ex.getCause());
  }

  @Test
  @DisplayName("an interrupted call keeps the interrupt flag")
  void interrupted() {
    wireMock.stubFor(post(urlEqualTo(PATH)).willReturn(okJson(completion("x", "stop"))));
    Thread.currentThread().interrupt();
    try {
      CloudChatException ex =
          assertThrows(
              CloudChatException.class,
              () ->
                  provider("k", Duration.ofSeconds(5))
                      .send(CloudChatRequest.of("m", null, null, "q")));
      assertEquals("Test API error (interrupted)", ex.getMessage());
      assertTrue(Thread.currentThread().isInterrupted());
    } finally {
      Thread.interrupted();
    }
  }

  @Test
  @DisplayName("usage: prompt and completion tokens")
  void usage() {
    wireMock.stubFor(
        post(urlEqualTo(PATH))
            .willReturn(
                okJson(
                    "{\"choices\":[{\"message\":{\"content\":\"a\"},\"finish_reason\":\"stop\"}],"
                        + "\"usage\":{\"prompt_tokens\":12,\"completion_tokens\":3}}")));
    CloudChatResponse r =
        provider("k", Duration.ofSeconds(5)).send(CloudChatRequest.of("m", null, null, "q"));
    assertEquals(12, r.inputTokens());
    assertEquals(3, r.outputTokens());
  }
}
