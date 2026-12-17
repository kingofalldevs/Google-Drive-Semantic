package com.example.demo.drive;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Splits text into overlapping chunks, preferring paragraph and sentence
 * boundaries when possible.
 */
@Component
@ConditionalOnProperty(name = "drive.enabled", havingValue = "true")
public class Chunker {

    private final int chunkSize;
    private final int overlap;

    public Chunker(
            @Value("${drive.chunk-size:800}") int chunkSize,
            @Value("${drive.chunk-overlap:120}") int overlap) {
        if (chunkSize <= 0) {
            throw new IllegalArgumentException("drive.chunk-size must be positive");
        }
        if (overlap < 0 || overlap >= chunkSize) {
            throw new IllegalArgumentException("drive.chunk-overlap must be in [0, chunk-size)");
        }
        this.chunkSize = chunkSize;
        this.overlap = overlap;
    }

    public List<String> chunk(String text) {
        String normalized = text.replace("\r\n", "\n").replace('\r', '\n').strip();
        if (normalized.isEmpty()) {
            return List.of();
        }
        if (normalized.length() <= chunkSize) {
            return List.of(normalized);
        }

        List<String> chunks = new ArrayList<>();
        int start = 0;
        while (start < normalized.length()) {
            int end = Math.min(start + chunkSize, normalized.length());
            if (end < normalized.length()) {
                end = findBoundary(normalized, start, end);
            }
            String piece = normalized.substring(start, end).strip();
            if (!piece.isEmpty()) {
                chunks.add(piece);
            }
            if (end >= normalized.length()) {
                break;
            }
            int next = end - overlap;
            // Never move backwards or fail to make progress.
            next = Math.max(next, start + 1);
            // Snap the next chunk's start forward to a word boundary so chunks
            // begin cleanly instead of mid-word.
            start = snapToWordStart(normalized, next, end);
        }
        return chunks;
    }

    /**
     * Moves {@code position} forward to the start of the next word (skipping
     * any partial word) without ever reaching or passing {@code limit}.
     */
    private static int snapToWordStart(String text, int position, int limit) {
        int pos = position;
        while (pos < limit && !Character.isWhitespace(text.charAt(pos))) {
            pos++;
        }
        while (pos < limit && Character.isWhitespace(text.charAt(pos))) {
            pos++;
        }
        return pos < limit ? pos : limit;
    }

    private int findBoundary(String text, int start, int end) {
        int minBoundary = Math.max(start + 1, start + chunkSize / 2);

        // Prefer a paragraph break, then a sentence end, then whitespace.
        int paragraph = text.lastIndexOf("\n\n", end);
        if (paragraph >= minBoundary) {
            return paragraph + 2;
        }
        for (int i = end - 1; i >= minBoundary; i--) {
            char c = text.charAt(i);
            if ((c == '.' || c == '!' || c == '?') && (i + 1 == text.length() || Character.isWhitespace(text.charAt(i + 1)))) {
                return i + 1;
            }
        }
        int whitespace = -1;
        for (int i = end - 1; i >= minBoundary; i--) {
            if (Character.isWhitespace(text.charAt(i))) {
                whitespace = i;
                break;
            }
        }
        return whitespace >= 0 ? whitespace : end;
    }
}
