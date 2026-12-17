package com.example.demo.drive;

import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.services.drive.Drive;
import com.google.api.services.drive.model.File;
import com.google.api.services.drive.model.FileList;
import com.google.auth.http.HttpCredentialsAdapter;
import com.google.auth.oauth2.GoogleCredentials;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Thin wrapper around the Google Drive v3 API.
 *
 * Authenticates with a service account. The key can be supplied either as the
 * raw JSON content of the service-account key or as a path to the JSON file.
 */
@Component
@ConditionalOnProperty(name = "drive.enabled", havingValue = "true")
public class DriveClient {

    public static final String FOLDER_MIME_TYPE = "application/vnd.google-apps.folder";
    public static final String GOOGLE_DOC_MIME_TYPE = "application/vnd.google-apps.document";
    public static final String GOOGLE_SHEET_MIME_TYPE = "application/vnd.google-apps.spreadsheet";
    public static final String GOOGLE_SLIDES_MIME_TYPE = "application/vnd.google-apps.presentation";

    private static final String FIELDS = "nextPageToken, files(id, name, mimeType, webViewLink, modifiedTime, size)";
    private static final int PAGE_SIZE = 100;

    private final Drive drive;

    public DriveClient(@Value("${drive.service-account-key}") String serviceAccountKey) throws IOException {
        GoogleCredentials credentials = loadCredentials(serviceAccountKey).createScoped(
                Collections.singletonList("https://www.googleapis.com/auth/drive.readonly"));
        this.drive = new Drive.Builder(
                new NetHttpTransport(),
                GsonFactory.getDefaultInstance(),
                new HttpCredentialsAdapter(credentials))
                .setApplicationName("spring-rag-demo")
                .build();
    }

    private static GoogleCredentials loadCredentials(String key) throws IOException {
        if (key == null || key.isBlank()) {
            throw new IllegalStateException(
                    "drive.service-account-key is empty; set DRIVE_SERVICE_ACCOUNT_KEY");
        }
        String trimmed = key.trim();
        try (InputStream in = trimmed.startsWith("{")
                ? new ByteArrayInputStream(trimmed.getBytes(StandardCharsets.UTF_8))
                : Files.newInputStream(Path.of(trimmed))) {
            return GoogleCredentials.fromStream(in);
        }
    }

    /**
     * Lists the direct children of a folder (non-trashed), following pagination.
     */
    public List<DriveFile> listChildren(String folderId) throws IOException {
        List<DriveFile> result = new ArrayList<>();
        String pageToken = null;
        do {
            FileList response = drive.files().list()
                    .setQ("'" + escape(folderId) + "' in parents and trashed = false")
                    .setPageSize(PAGE_SIZE)
                    .setPageToken(pageToken)
                    .setFields(FIELDS)
                    .execute();
            if (response.getFiles() != null) {
                for (File file : response.getFiles()) {
                    result.add(DriveFile.from(file));
                }
            }
            pageToken = response.getNextPageToken();
        } while (pageToken != null && !pageToken.isEmpty());
        return result;
    }

    /**
     * Exports a Google-native document (Docs, Sheets, Slides) to the given MIME type as text.
     */
    public String exportText(String fileId, String exportMimeType) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        drive.files().export(fileId, exportMimeType).executeMediaAndDownloadTo(out);
        return out.toString(StandardCharsets.UTF_8);
    }

    /**
     * Downloads a binary file (PDF, plain text, etc.) as bytes.
     */
    public byte[] download(String fileId) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        drive.files().get(fileId).executeMediaAndDownloadTo(out);
        return out.toByteArray();
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("'", "\\'");
    }
}
