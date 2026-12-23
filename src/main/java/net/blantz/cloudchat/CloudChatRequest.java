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

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * One provider-neutral chat request: an optional system message, prior turns, and the new user
 * turn. {@code null} numeric options are left out of the request (the provider's default applies).
 *
 * @param model the provider's model id
 * @param system the system message, or {@code null} for none
 * @param history prior user and assistant turns
 * @param userPrompt the new user turn
 * @param imageUrls image URLs ({@code data:} URLs included) attached to the user turn
 * @param maxTokens {@code max_tokens}, or {@code null}
 * @param temperature {@code temperature}, or {@code null}
 * @param extraFields provider-specific top-level body fields, added as-is
 */
public record CloudChatRequest(
    String model,
    @Nullable String system,
    List<ChatTurn> history,
    String userPrompt,
    List<String> imageUrls,
    @Nullable Integer maxTokens,
    @Nullable Double temperature,
    Map<String, Object> extraFields) {

  /** Normalizes {@code null} collections to empty ones. */
  // PMD reads a compact constructor's parameter reassignments as unused; they are the fields.
  @SuppressWarnings("PMD.UnusedAssignment")
  public CloudChatRequest {
    history = history == null ? List.of() : List.copyOf(history);
    imageUrls = imageUrls == null ? List.of() : List.copyOf(imageUrls);
    extraFields = extraFields == null ? Map.of() : new LinkedHashMap<>(extraFields);
  }

  /**
   * Creates a request with no options set.
   *
   * @param model the provider's model id
   * @param system the system message, or {@code null}
   * @param history prior turns
   * @param userPrompt the new user turn
   * @return the request
   */
  public static CloudChatRequest of(
      final String model,
      final @Nullable String system,
      final List<ChatTurn> history,
      final String userPrompt) {
    return new CloudChatRequest(
        model, system, history, userPrompt, List.of(), null, null, Map.of());
  }

  /**
   * Returns a copy with {@code max_tokens} set.
   *
   * @param value the token limit
   * @return the new request
   */
  public CloudChatRequest withMaxTokens(final Integer value) {
    return new CloudChatRequest(
        model, system, history, userPrompt, imageUrls, value, temperature, extraFields);
  }

  /**
   * Returns a copy with {@code temperature} set.
   *
   * @param value the sampling temperature
   * @return the new request
   */
  public CloudChatRequest withTemperature(final Double value) {
    return new CloudChatRequest(
        model, system, history, userPrompt, imageUrls, maxTokens, value, extraFields);
  }

  /**
   * Returns a copy with images attached to the user turn.
   *
   * @param urls the image URLs
   * @return the new request
   */
  public CloudChatRequest withImages(final List<String> urls) {
    return new CloudChatRequest(
        model, system, history, userPrompt, urls, maxTokens, temperature, extraFields);
  }

  /**
   * Returns a copy with one more provider-specific top-level body field.
   *
   * @param name the field name
   * @param value the value (serialized with Jackson)
   * @return the new request
   */
  public CloudChatRequest withExtra(final String name, final Object value) {
    final Map<String, Object> extras = new LinkedHashMap<>(extraFields);
    extras.put(name, value);
    return new CloudChatRequest(
        model, system, history, userPrompt, imageUrls, maxTokens, temperature, extras);
  }
}
