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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Anthropic's Messages API ({@code POST /v1/messages}, or any endpoint speaking it, such as the
 * cluster router's own).
 *
 * <p>Sends {@code x-api-key} (when a key is given) and {@code anthropic-version: 2023-06-01}. The
 * answer is the {@code text} blocks joined — current Claude models can open with {@code thinking}
 * blocks. A {@code stop_reason} of {@code refusal} is an error; a reply cut off by {@code
 * max_tokens} after some text is returned with a warning.
 */
public final class AnthropicMessagesChatProvider implements CloudChatProvider {

  private static final Logger log = LoggerFactory.getLogger(AnthropicMessagesChatProvider.class);

  /** The {@code anthropic-version} header value sent with every request. */
  public static final String API_VERSION = "2023-06-01";

  /** {@code max_tokens} sent when a request sets none (the field is required). */
  public static final int DEFAULT_MAX_TOKENS = 4096;

  private static final String TEXT = "text";
  private static final String REFUSAL = "refusal";
  private static final String MAX_TOKENS = "max_tokens";

  private final String name;
  private final String url;
  private final @Nullable String apiKey;
  private final Duration timeout;
  private final Map<String, String> extraHeaders;
  private final CloudHttp http;

  /**
   * Creates the provider.
   *
   * @param name the provider name that prefixes error messages
   * @param url the full Messages API URL
   * @param apiKey the {@code x-api-key} value, or {@code null} to send none
   * @param timeout the request timeout
   * @param extraHeaders further headers (e.g. {@code anthropic-beta})
   * @param http the shared HTTP helper
   */
  public AnthropicMessagesChatProvider(
      final String name,
      final String url,
      final @Nullable String apiKey,
      final Duration timeout,
      final Map<String, String> extraHeaders,
      final CloudHttp http) {
    this.name = name;
    this.url = url;
    this.apiKey = apiKey;
    this.timeout = timeout;
    this.extraHeaders = Map.copyOf(extraHeaders);
    this.http = http;
  }

  @Override
  public String name() {
    return name;
  }

  @Override
  public CloudChatResponse send(final CloudChatRequest request) {
    if (!request.imageUrls().isEmpty()) {
      throw new IllegalArgumentException(name + ": image input is not supported");
    }
    final Map<String, String> headers = new LinkedHashMap<>(extraHeaders);
    headers.put("anthropic-version", API_VERSION);
    if (apiKey != null) {
      headers.put("x-api-key", apiKey);
    }
    final JsonNode root = http.postJson(name, url, headers, body(request), timeout);
    return parse(root);
  }

  private ObjectNode body(final CloudChatRequest request) {
    final ObjectNode payload = http.mapper().createObjectNode();
    payload.put("model", request.model());
    payload.put(
        "max_tokens", request.maxTokens() != null ? request.maxTokens() : DEFAULT_MAX_TOKENS);
    if (request.temperature() != null) {
      payload.put("temperature", request.temperature());
    }
    if (request.system() != null) {
      payload.put("system", request.system());
    }
    request.extraFields().forEach((k, v) -> payload.set(k, http.mapper().valueToTree(v)));
    final ArrayNode messages = payload.putArray("messages");
    ChatTurn.appendAll(messages, request.history());
    messages.addObject().put("role", "user").put("content", request.userPrompt());
    return payload;
  }

  /** Reads the answer: refusal check first, then the {@code text} blocks joined. */
  private CloudChatResponse parse(final JsonNode root) {
    final String stopReason = root.path("stop_reason").asText("unknown");
    if (REFUSAL.equals(stopReason)) {
      throw new CloudChatException(
          name
              + " declined the request (stop_reason=refusal, category="
              + root.path("stop_details").path("category").asText("unknown")
              + ")",
          null);
    }
    final StringBuilder answer = new StringBuilder();
    for (final JsonNode block : root.path("content")) {
      if (TEXT.equals(block.path("type").asText())) {
        answer.append(block.path(TEXT).asText());
      }
    }
    final String text = answer.toString().strip();
    if (MAX_TOKENS.equals(stopReason) && !text.isEmpty()) {
      log.warn("{}: response truncated at max_tokens", name);
    }
    final JsonNode usage = root.path("usage");
    return new CloudChatResponse(
        text,
        stopReason,
        CloudChatResponse.tokens(
            usage, "input_tokens", "cache_creation_input_tokens", "cache_read_input_tokens"),
        CloudChatResponse.tokens(usage, "output_tokens"));
  }
}
