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

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("CloudHttp")
class CloudHttpTest {

  private final CloudHttp http = new CloudHttp(new ObjectMapper());

  @Test
  @DisplayName("errorDetail reads Ollama's string error, OpenAI/Anthropic's message, else the type")
  void errorDetailShapes() {
    assertAll(
        () ->
            assertEquals(
                "\"x/flux2-klein:4b\" does not support chat",
                http.errorDetail("{\"error\":\"\\\"x/flux2-klein:4b\\\" does not support chat\"}")),
        () -> assertEquals("bad key", http.errorDetail("{\"error\":{\"message\":\"bad key\"}}")),
        () -> assertEquals("overloaded", http.errorDetail("{\"error\":{\"type\":\"overloaded\"}}")),
        () -> assertEquals("", http.errorDetail("{\"error\":{}}")),
        () -> assertEquals("", http.errorDetail("{\"message\":\"no error field\"}")),
        () -> assertEquals("", http.errorDetail("Internal Server Error")),
        () -> assertEquals("", http.errorDetail(null)));
  }

  @Test
  @DisplayName("errorDetail collapses whitespace and truncates long messages")
  void errorDetailTruncates() {
    String detail = http.errorDetail("{\"error\":\"" + "x".repeat(500) + "\"}");
    assertEquals(CloudHttp.MAX_DETAIL + 1, detail.length());
    assertTrue(detail.endsWith("…"));

    String exact = "y".repeat(CloudHttp.MAX_DETAIL);
    assertEquals(exact, http.errorDetail("{\"error\":\"" + exact + "\"}"));
  }

  @Test
  @DisplayName("describe prints whole seconds as s and anything else as ms")
  void describe() {
    assertEquals("60s", CloudHttp.describe(Duration.ofSeconds(60)));
    assertEquals("1500ms", CloudHttp.describe(Duration.ofMillis(1500)));
  }
}
