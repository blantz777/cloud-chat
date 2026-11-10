package com.lantz.cloudchat;

/**
 * A provider's reply.
 *
 * @param text the answer text, stripped; empty when the provider returned none
 * @param stopReason why generation stopped ({@code finish_reason} / {@code stop_reason}), or {@code
 *     "unknown"}
 */
public record CloudChatResponse(String text, String stopReason) {}
