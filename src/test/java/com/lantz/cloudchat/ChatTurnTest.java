package com.lantz.cloudchat;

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
