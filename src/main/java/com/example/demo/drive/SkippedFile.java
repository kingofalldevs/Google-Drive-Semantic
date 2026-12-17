package com.example.demo.drive;

/**
 * A Drive file that was not indexed, with the reason why.
 */
public record SkippedFile(String fileId, String name, String reason) {

    public static final String UNSUPPORTED_MIME = "UNSUPPORTED_MIME";
    public static final String EMPTY_TEXT = "EMPTY_TEXT";
    public static final String ERROR = "ERROR";
}
