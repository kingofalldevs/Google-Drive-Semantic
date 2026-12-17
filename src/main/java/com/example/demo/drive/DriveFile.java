package com.example.demo.drive;

import com.google.api.services.drive.model.File;

/**
 * Lightweight view of a Drive file, independent of the Drive API model.
 */
public record DriveFile(
        String id,
        String name,
        String mimeType,
        String webViewLink,
        String modifiedTime,
        Long size) {

    public boolean isFolder() {
        return DriveClient.FOLDER_MIME_TYPE.equals(mimeType);
    }

    public static DriveFile from(File file) {
        return new DriveFile(
                file.getId(),
                file.getName(),
                file.getMimeType(),
                file.getWebViewLink(),
                file.getModifiedTime() == null ? null : file.getModifiedTime().toStringRfc3339(),
                file.getSize());
    }
}
