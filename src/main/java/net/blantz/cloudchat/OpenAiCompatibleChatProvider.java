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
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * An OpenAI-compatible {@code /chat/completions} endpoint: Groq, Gemini's {@code /v1beta/openai}
 * shim, a proxied OpenAI-type backend, or an Ollama/router {@code /v1/chat/completions}.
 *
 * <p>Sends {@code Authorization: Bearer <key>} when a key is given; reads {@code
 * choices[0].message.content} and {@code choices[0].finish_reason}.
 */
public final class OpenAiCompatibleChatProvider implements CloudChatProvider {

  private static final String CONTENT = "content";

  private final String name;
  private final String url;
  private final @Nullable String apiKey;
  private final Duration timeout;
  private final CloudHttp http;

  /**
   * Creates the provider.
   *
   * @param name the provider name that prefixes error messages
   * @param url the full chat-completions URL
   * @param apiKey the bearer token, or {@code null} to send no {@code Authorization} header
   * @param timeout the request timeout
   * @param http the shared HTTP helper
   */
  public OpenAiCompatibleChatProvider(
      final String name,
      final String url,
      final @Nullable String apiKey,
      final Duration timeout,
      final CloudHttp http) {
    this.name = name;
    this.url = url;
    this.apiKey = apiKey;
    this.timeout = timeout;
    this.http = http;
  }

  @Override
  public String name() {
    return name;
  }

  @Override
  public CloudChatResponse send(final CloudChatRequest request) {
    final Map<String, String> headers =
        apiKey == null ? Map.of() : Map.of("Authorization", "Bearer " + apiKey);
    final JsonNode root = http.postJson(name, url, headers, body(request), timeout);
    final JsonNode choice = root.path("choices").path(0);
    final JsonNode usage = root.path("usage");
    return new CloudChatResponse(
        choice.path("message").path(CONTENT).asText("").strip(),
        choice.path("finish_reason").asText("unknown"),
        CloudChatResponse.tokens(usage, "prompt_tokens"),
        CloudChatResponse.tokens(usage, "completion_tokens"));
  }

  private ObjectNode body(final CloudChatRequest request) {
    final ObjectNode payload = http.mapper().createObjectNode();
    payload.put("model", request.model());
    if (request.temperature() != null) {
      payload.put("temperature", request.temperature());
    }
    if (request.maxTokens() != null) {
      payload.put("max_tokens", request.maxTokens());
    }
    request.extraFields().forEach((k, v) -> payload.set(k, http.mapper().valueToTree(v)));
    final ArrayNode messages = payload.putArray("messages");
    if (request.system() != null) {
      messages.addObject().put("role", "system").put(CONTENT, request.system());
    }
    ChatTurn.appendAll(messages, request.history());
    final ObjectNode user = messages.addObject().put("role", "user");
    if (request.imageUrls().isEmpty()) {
      user.put(CONTENT, request.userPrompt());
    } else {
      final ArrayNode parts = user.putArray(CONTENT);
      parts.addObject().put("type", "text").put("text", request.userPrompt());
      for (final String imageUrl : request.imageUrls()) {
        parts.addObject().put("type", "image_url").putObject("image_url").put("url", imageUrl);
      }
    }
    return payload;
  }
}
