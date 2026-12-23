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

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.MissingNode;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Map;

/**
 * The JSON-over-HTTP POST every chat provider makes: one {@link HttpClient} (10 s connect timeout),
 * a per-request timeout, and one way of reporting failures.
 *
 * <p>Failures become a {@link CloudChatException} whose message is {@code "<name> error
 * (<reason>)"}: {@code HTTP <status>} plus the provider's own short error message when the body is
 * a JSON error object, {@code timed out after <n>s}, {@code connection failed}, or {@code malformed
 * response body}. The raw response body is never put in a message (it may be an HTML error page,
 * echo the request, or carry a stack trace); the provider's error message is kept because callers
 * act on it (e.g. Ollama's {@code "... does not support chat"}).
 */
public final class CloudHttp {

  /** Connect timeout shared by every provider. */
  static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);

  private static final int HTTP_OK = 200;

  /** Longest provider error message kept in an exception message. */
  static final int MAX_DETAIL = 200;

  private final HttpClient http;
  private final ObjectMapper mapper;

  /**
   * Creates the helper with its own {@link HttpClient}.
   *
   * @param mapper the Jackson mapper for request and response bodies
   */
  public CloudHttp(final ObjectMapper mapper) {
    this(HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build(), mapper);
  }

  /**
   * Creates the helper around an existing client (tests).
   *
   * @param http the HTTP client
   * @param mapper the Jackson mapper
   */
  public CloudHttp(final HttpClient http, final ObjectMapper mapper) {
    this.http = http;
    this.mapper = mapper;
  }

  /**
   * Returns the Jackson mapper used for bodies.
   *
   * @return the mapper
   */
  public ObjectMapper mapper() {
    return mapper;
  }

  /**
   * POSTs a JSON body and returns the parsed {@code 200} response.
   *
   * @param name the provider name that prefixes error messages
   * @param url the endpoint URL
   * @param headers request headers besides {@code Content-Type}
   * @param body the request body
   * @param timeout the request timeout
   * @return the parsed response body
   * @throws CloudChatException on a non-200 status, a timeout, a connection or I/O failure, an
   *     interrupt, or a body that is not JSON
   */
  public JsonNode postJson(
      final String name,
      final String url,
      final Map<String, String> headers,
      final JsonNode body,
      final Duration timeout) {
    final HttpResponse<String> response = send(name, request(url, headers, body, timeout), timeout);
    if (response.statusCode() != HTTP_OK) {
      final String detail = errorDetail(response.body());
      throw new CloudChatException(
          name
              + " error (HTTP "
              + response.statusCode()
              + (detail.isEmpty() ? "" : ": " + detail)
              + ")",
          response.statusCode(),
          null);
    }
    try {
      return mapper.readTree(response.body());
    } catch (JsonProcessingException e) {
      throw new CloudChatException(name + " error (malformed response body)", e);
    }
  }

  private HttpRequest request(
      final String url,
      final Map<String, String> headers,
      final JsonNode body,
      final Duration timeout) {
    final HttpRequest.Builder builder =
        HttpRequest.newBuilder()
            .uri(URI.create(url))
            .header("Content-Type", "application/json")
            .timeout(timeout)
            .POST(HttpRequest.BodyPublishers.ofString(body.toString()));
    headers.forEach(builder::header);
    return builder.build();
  }

  private HttpResponse<String> send(
      final String name, final HttpRequest request, final Duration timeout) {
    try {
      return http.send(request, HttpResponse.BodyHandlers.ofString());
    } catch (HttpTimeoutException e) {
      throw new CloudChatException(name + " error (timed out after " + describe(timeout) + ")", e);
    } catch (IOException e) {
      throw new CloudChatException(
          name + " error (connection failed: " + e.getClass().getSimpleName() + ")", e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new CloudChatException(name + " error (interrupted)", e);
    }
  }

  /** {@code "60s"}, or {@code "300ms"} for a timeout that is not whole seconds. */
  static String describe(final Duration timeout) {
    final long millis = timeout.toMillis();
    return millis % 1000 == 0 ? millis / 1000 + "s" : millis + "ms";
  }

  /**
   * The provider's own error message from a JSON error body ({@code {"error": "..."}} as Ollama
   * sends, or {@code {"error": {"message": "...", "type": "..."}}} as OpenAI and Anthropic send),
   * on one line and at most {@link #MAX_DETAIL} characters; empty for any other body.
   */
  String errorDetail(final String body) {
    JsonNode error;
    try {
      error = mapper.readTree(body == null ? "" : body).path("error");
    } catch (JsonProcessingException e) {
      error = MissingNode.getInstance();
    }
    String text = error.isTextual() ? error.asText() : error.path("message").asText("");
    if (text.isBlank()) {
      text = error.path("type").asText("");
    }
    text = text.replaceAll("\\s+", " ").strip();
    return text.length() > MAX_DETAIL ? text.substring(0, MAX_DETAIL) + "…" : text;
  }
}
