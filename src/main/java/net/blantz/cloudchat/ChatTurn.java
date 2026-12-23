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

import com.fasterxml.jackson.databind.node.ArrayNode;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * One prior turn of a conversation: who said it and the text. Both the OpenAI and the Anthropic
 * formats send it as {@code {"role": "user"|"assistant", "content": "..."}}.
 *
 * @param role who said it
 * @param text what was said
 */
public record ChatTurn(Role role, String text) {

  /** Who said a turn. */
  public enum Role {
    /** The user. */
    USER,
    /** The model. */
    ASSISTANT;

    /**
     * Returns the wire name, {@code "user"} or {@code "assistant"}.
     *
     * @return the role as sent
     */
    public String wireName() {
      return name().toLowerCase(Locale.ROOT);
    }
  }

  /** Rejects a missing role or text. */
  public ChatTurn {
    Objects.requireNonNull(role, "role");
    Objects.requireNonNull(text, "text");
  }

  /**
   * Creates a user turn.
   *
   * @param text what the user said
   * @return the turn
   */
  public static ChatTurn user(final String text) {
    return new ChatTurn(Role.USER, text);
  }

  /**
   * Creates an assistant turn.
   *
   * @param text what the model answered
   * @return the turn
   */
  public static ChatTurn assistant(final String text) {
    return new ChatTurn(Role.ASSISTANT, text);
  }

  /**
   * Appends {@code history} to a wire {@code messages} array.
   *
   * @param messages the {@code messages} array being built
   * @param history the prior turns
   */
  static void appendAll(final ArrayNode messages, final List<ChatTurn> history) {
    for (final ChatTurn turn : history) {
      messages.addObject().put("role", turn.role().wireName()).put("content", turn.text());
    }
  }
}
