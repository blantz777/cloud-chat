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

import org.jspecify.annotations.Nullable;

/**
 * A failed call to a chat provider (cloud API or another LLM endpoint).
 *
 * <p>The message names the provider and the reason (HTTP status plus the provider's own short error
 * message, a timeout, a connection failure, a malformed body) — never the raw response body, which
 * can echo request content or carry a server stack trace. The underlying exception, when there is
 * one, is kept as the cause, so connectivity checks that walk the cause chain still work.
 */
public class CloudChatException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  /** HTTP status of the failed response, or {@code 0} when the call never got one. */
  private final int status;

  /**
   * Creates an exception for a failure without an HTTP status.
   *
   * @param message the provider-prefixed message
   * @param cause the underlying failure, or {@code null}
   */
  public CloudChatException(final String message, final @Nullable Throwable cause) {
    this(message, 0, cause);
  }

  /**
   * Creates an exception.
   *
   * @param message the provider-prefixed message
   * @param status the HTTP status, or {@code 0}
   * @param cause the underlying failure, or {@code null}
   */
  public CloudChatException(
      final String message, final int status, final @Nullable Throwable cause) {
    super(message, cause);
    this.status = status;
  }

  /**
   * Returns the HTTP status of the failed response.
   *
   * @return the status, or {@code 0} when there was no response
   */
  public int status() {
    return status;
  }
}
