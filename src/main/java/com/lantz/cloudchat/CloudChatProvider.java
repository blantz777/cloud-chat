package com.lantz.cloudchat;

/**
 * A chat endpoint reached over HTTP: an OpenAI-compatible chat-completions API ({@link
 * OpenAiCompatibleChatProvider}) or Anthropic's Messages API ({@link
 * AnthropicMessagesChatProvider}).
 *
 * <p>Every failure is a {@link CloudChatException} whose message starts with {@link #name()}.
 */
public interface CloudChatProvider {

  /**
   * Returns the provider's name, the prefix of its error messages (e.g. {@code "Groq API"}).
   *
   * @return the name
   */
  String name();

  /**
   * Sends one request and returns the reply, which may have empty text.
   *
   * @param request the request
   * @return the reply
   * @throws CloudChatException when the call fails
   */
  CloudChatResponse send(CloudChatRequest request);

  /**
   * Sends one request and returns its answer text; an empty answer (reasoning that used up {@code
   * max_tokens}, a safety block) is an error rather than a blank string.
   *
   * @param request the request
   * @return the non-empty answer text
   * @throws CloudChatException when the call fails or the reply has no answer text
   */
  default String answer(final CloudChatRequest request) {
    final CloudChatResponse response = send(request);
    if (response.text().isEmpty()) {
      throw new CloudChatException(
          name() + " response contained no answer text (stop_reason=" + response.stopReason() + ")",
          null);
    }
    return response.text();
  }
}
