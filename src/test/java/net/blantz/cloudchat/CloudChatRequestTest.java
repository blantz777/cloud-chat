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

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("CloudChatRequest")
class CloudChatRequestTest {

  @Test
  @DisplayName("null collections become empty ones")
  void nullCollections() {
    final CloudChatRequest request =
        new CloudChatRequest("m", null, null, "p", null, null, null, null);
    assertEquals(List.of(), request.history());
    assertEquals(List.of(), request.imageUrls());
    assertEquals(Map.of(), request.extraFields());
  }

  @Test
  @DisplayName("given collections are kept as copies")
  void givenCollections() {
    final List<ChatTurn> history = List.of(ChatTurn.user("q"));
    final List<String> images = List.of("http://x/i.png");
    final CloudChatRequest request =
        new CloudChatRequest("m", "s", history, "p", images, 5, 0.5, Map.of("k", "v"));
    assertEquals(history, request.history());
    assertEquals(images, request.imageUrls());
    assertEquals(Map.of("k", "v"), request.extraFields());
  }
}
