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
import org.jspecify.annotations.Nullable;

/**
 * A provider's reply.
 *
 * @param text the answer text, stripped; empty when the provider returned none
 * @param stopReason why generation stopped ({@code finish_reason} / {@code stop_reason}), or {@code
 *     "unknown"}
 * @param inputTokens the input tokens the provider billed (Anthropic's cache reads and writes
 *     included), or {@code null} when it reported none
 * @param outputTokens the output tokens the provider billed, or {@code null} when it reported none
 */
public record CloudChatResponse(
    String text, String stopReason, @Nullable Integer inputTokens, @Nullable Integer outputTokens) {

  /**
   * A reply without token usage.
   *
   * @param text the answer text
   * @param stopReason why generation stopped
   */
  public CloudChatResponse(final String text, final String stopReason) {
    this(text, stopReason, null, null);
  }

  /**
   * Reads one count from a {@code usage} object: the sum of the named fields that are present, or
   * {@code null} when none is.
   *
   * @param usage the provider's {@code usage} object (may be missing)
   * @param fields the fields to add up
   * @return the count, or {@code null}
   */
  static @Nullable Integer tokens(final JsonNode usage, final String... fields) {
    Integer total = null;
    for (final String field : fields) {
      final JsonNode count = usage.path(field);
      if (count.isNumber()) total = (total == null ? 0 : total) + count.asInt();
    }
    return total;
  }
}
