package com.lantz.cloudchat;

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
