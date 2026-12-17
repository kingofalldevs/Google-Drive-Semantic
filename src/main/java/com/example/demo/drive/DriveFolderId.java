package com.example.demo.drive;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extracts a Drive folder ID from either a bare ID or a Drive folder URL.
 */
final class DriveFolderId {

    private static final Pattern URL_FOLDER = Pattern.compile("/folders/([A-Za-z0-9_-]+)");
    private static final Pattern URL_ID_PARAM = Pattern.compile("[?&]id=([A-Za-z0-9_-]+)");

    private DriveFolderId() {
    }

    static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return trimmed;
        }
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            return trimmed;
        }
        Matcher folder = URL_FOLDER.matcher(trimmed);
        if (folder.find()) {
            return folder.group(1);
        }
        Matcher idParam = URL_ID_PARAM.matcher(trimmed);
        if (idParam.find()) {
            return idParam.group(1);
        }
        return trimmed;
    }
}
