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

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("ChatTurn")
class ChatTurnTest {

  @Test
  @DisplayName("factories set the role; the wire name is lower case")
  void factories() {
    assertEquals(new ChatTurn(ChatTurn.Role.USER, "q"), ChatTurn.user("q"));
    assertEquals(ChatTurn.Role.ASSISTANT, ChatTurn.assistant("a").role());
    assertEquals("user", ChatTurn.Role.USER.wireName());
    assertEquals("assistant", ChatTurn.Role.ASSISTANT.wireName());
  }

  @Test
  @DisplayName("role and text are required")
  void required() {
    assertThrows(NullPointerException.class, () -> new ChatTurn(null, "x"));
    assertThrows(NullPointerException.class, () -> ChatTurn.user(null));
  }
}
