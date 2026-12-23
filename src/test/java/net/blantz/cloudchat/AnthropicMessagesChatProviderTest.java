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
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("AnthropicMessagesChatProvider")
class AnthropicMessagesChatProviderTest {

  private static final String PATH = "/v1/messages";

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

  private AnthropicMessagesChatProvider provider(String apiKey, Duration timeout) {
    return new AnthropicMessagesChatProvider(
        "Claude", url, apiKey, timeout, Map.of("anthropic-beta", "b1"), http);
  }

  private void stub(String body) {
    wireMock.stubFor(post(urlEqualTo(PATH)).willReturn(okJson(body)));
  }

  @Test
  @DisplayName("success: headers, system, history, extras; thinking skipped, text blocks joined")
  void success() {
    stub(
        "{\"stop_reason\":\"end_turn\",\"content\":["
            + "{\"type\":\"thinking\",\"thinking\":\"hmm\"},"
            + "{\"type\":\"text\",\"text\":\"Hello \"},{\"type\":\"text\",\"text\":\"there\"}]}");
    CloudChatRequest request =
        CloudChatRequest.of(
                "claude", "sys", List.of(ChatTurn.user("q1"), ChatTurn.assistant("a1")), "q2")
            .withMaxTokens(100)
            .withTemperature(0.5)
            .withExtra("fallbacks", "default");

    assertEquals(
        new CloudChatResponse("Hello there", "end_turn"),
        provider("key", Duration.ofSeconds(5)).send(request));
    wireMock.verify(
        postRequestedFor(urlEqualTo(PATH))
            .withHeader("x-api-key", equalTo("key"))
            .withHeader("anthropic-version", equalTo(AnthropicMessagesChatProvider.API_VERSION))
            .withHeader("anthropic-beta", equalTo("b1"))
            .withRequestBody(matchingJsonPath("$.system", equalTo("sys")))
            .withRequestBody(matchingJsonPath("$.max_tokens", equalTo("100")))
            .withRequestBody(matchingJsonPath("$.temperature", equalTo("0.5")))
            .withRequestBody(matchingJsonPath("$.fallbacks", equalTo("default")))
            .withRequestBody(matchingJsonPath("$.messages.length()", equalTo("3")))
            .withRequestBody(matchingJsonPath("$.messages[1].role", equalTo("assistant"))));
  }

  @Test
  @DisplayName("no key, no system, no max_tokens: no x-api-key, default max_tokens")
  void minimalRequest() {
    stub("{\"content\":[{\"type\":\"text\",\"text\":\"ok\"}]}");

    assertEquals(
        "ok",
        provider(null, Duration.ofSeconds(5)).answer(CloudChatRequest.of("m", null, null, "q")));
    wireMock.verify(
        postRequestedFor(urlEqualTo(PATH))
            .withoutHeader("x-api-key")
            .withRequestBody(notContaining("\"system\""))
            .withRequestBody(notContaining("\"temperature\""))
            .withRequestBody(
                matchingJsonPath(
                    "$.max_tokens",
                    equalTo(String.valueOf(AnthropicMessagesChatProvider.DEFAULT_MAX_TOKENS)))));
  }

  @Test
  @DisplayName("HTTP error: status and the provider's error message")
  void httpError() {
    wireMock.stubFor(
        post(urlEqualTo(PATH))
            .willReturn(
                aResponse()
                    .withStatus(401)
                    .withBody(
                        "{\"type\":\"error\",\"error\":{\"type\":\"authentication_error\","
                            + "\"message\":\"invalid x-api-key\"}}")));

    CloudChatException ex =
        assertThrows(
            CloudChatException.class,
            () ->
                provider("bad", Duration.ofSeconds(5))
                    .send(CloudChatRequest.of("m", null, null, "q")));

    assertEquals("Claude error (HTTP 401: invalid x-api-key)", ex.getMessage());
    assertEquals(401, ex.status());
  }

  @Test
  @DisplayName("timeout is reported as 'timed out'")
  void timeout() {
    wireMock.stubFor(
        post(urlEqualTo(PATH))
            .willReturn(
                okJson("{\"content\":[{\"type\":\"text\",\"text\":\"x\"}]}").withFixedDelay(2000)));

    CloudChatException ex =
        assertThrows(
            CloudChatException.class,
            () ->
                provider("k", Duration.ofMillis(300))
                    .send(CloudChatRequest.of("m", null, null, "q")));

    assertTrue(ex.getMessage().contains("timed out"), ex.getMessage());
    assertInstanceOf(HttpTimeoutException.class, ex.getCause());
  }

  @Test
  @DisplayName("malformed 200 body is an error")
  void malformedBody() {
    stub("<<<");

    CloudChatException ex =
        assertThrows(
            CloudChatException.class,
            () ->
                provider("k", Duration.ofSeconds(5))
                    .send(CloudChatRequest.of("m", null, null, "q")));

    assertEquals("Claude error (malformed response body)", ex.getMessage());
  }

  @Test
  @DisplayName("stop_reason=refusal is an error naming the category")
  void refusal() {
    stub("{\"stop_reason\":\"refusal\",\"stop_details\":{\"category\":\"cyber\"},\"content\":[]}");

    CloudChatException ex =
        assertThrows(
            CloudChatException.class,
            () ->
                provider("k", Duration.ofSeconds(5))
                    .send(CloudChatRequest.of("m", null, null, "q")));

    assertEquals(
        "Claude declined the request (stop_reason=refusal, category=cyber)", ex.getMessage());
  }

  @Test
  @DisplayName("max_tokens: partial text is returned with a warning; no text makes answer() throw")
  void maxTokens() {
    stub("{\"stop_reason\":\"max_tokens\",\"content\":[{\"type\":\"text\",\"text\":\"part\"}]}");
    AnthropicMessagesChatProvider p = provider("k", Duration.ofSeconds(5));
    CapturingLogProvider.clear();
    assertEquals("part", p.answer(CloudChatRequest.of("m", null, null, "q")));
    assertEquals(List.of(TRUNCATED_WARNING), truncationWarnings());

    stub("{\"stop_reason\":\"max_tokens\",\"content\":[{\"type\":\"thinking\"}]}");
    CapturingLogProvider.clear();
    CloudChatException ex =
        assertThrows(
            CloudChatException.class, () -> p.answer(CloudChatRequest.of("m", null, null, "q")));
    assertTrue(ex.getMessage().contains("stop_reason=max_tokens"), ex.getMessage());
    assertEquals(List.of(), truncationWarnings());
  }

  @Test
  @DisplayName("a complete reply (end_turn) logs no truncation warning")
  void noWarningWhenComplete() {
    stub("{\"stop_reason\":\"end_turn\",\"content\":[{\"type\":\"text\",\"text\":\"done\"}]}");
    CapturingLogProvider.clear();

    assertEquals(
        "done",
        provider("k", Duration.ofSeconds(5)).answer(CloudChatRequest.of("m", null, null, "q")));
    assertEquals(List.of(), truncationWarnings());
  }

  @Test
  @DisplayName("only text blocks count: a text field on another block type is ignored")
  void nonTextBlockIgnored() {
    stub(
        "{\"stop_reason\":\"end_turn\",\"content\":["
            + "{\"type\":\"tool_use\",\"text\":\"not me\"},"
            + "{\"type\":\"text\",\"text\":\"answer\"}]}");

    assertEquals(
        "answer",
        provider("k", Duration.ofSeconds(5)).answer(CloudChatRequest.of("m", null, null, "q")));
  }

  @Test
  @DisplayName("name() is the configured name")
  void name() {
    assertEquals("Claude", provider("k", Duration.ofSeconds(5)).name());
  }

  private static final String TRUNCATED_WARNING =
      "WARN "
          + AnthropicMessagesChatProvider.class.getName()
          + ": Claude: response truncated at max_tokens";

  private static List<String> truncationWarnings() {
    return CapturingLogProvider.EVENTS.stream().filter(e -> e.contains("truncated")).toList();
  }

  @Test
  @DisplayName("images are rejected before any call")
  void imagesUnsupported() {
    AnthropicMessagesChatProvider p = provider("k", Duration.ofSeconds(5));
    CloudChatRequest request =
        CloudChatRequest.of("m", null, null, "q").withImages(List.of("data:x"));

    assertThrows(IllegalArgumentException.class, () -> p.send(request));
    assertEquals(0, wireMock.getAllServeEvents().size());
  }

  @Test
  @DisplayName("usage: input counts cache reads and writes; missing usage is null")
  void usage() {
    stub(
        "{\"stop_reason\":\"end_turn\",\"content\":[{\"type\":\"text\",\"text\":\"a\"}],"
            + "\"usage\":{\"input_tokens\":10,\"cache_read_input_tokens\":5,"
            + "\"cache_creation_input_tokens\":2,\"output_tokens\":7}}");
    AnthropicMessagesChatProvider p = provider("k", Duration.ofSeconds(5));
    CloudChatResponse r = p.send(CloudChatRequest.of("m", null, null, "q"));
    assertEquals(17, r.inputTokens());
    assertEquals(7, r.outputTokens());

    stub("{\"stop_reason\":\"end_turn\",\"content\":[{\"type\":\"text\",\"text\":\"a\"}]}");
    CloudChatResponse none = p.send(CloudChatRequest.of("m", null, null, "q"));
    assertEquals(null, none.inputTokens());
    assertEquals(null, none.outputTokens());
    assertEquals(new CloudChatResponse("t", "s", null, null), new CloudChatResponse("t", "s"));
  }
}
