package com.example.bookstore.service;

import com.example.bookstore.exception.BusinessLogicException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileUploadServiceTest {

    private static final String VALID_PNG_BASE64 =
            "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMBA6D9Y1sAAAAASUVORK5CYII=";

    @TempDir
    Path tempDir;

    private FileUploadService fileUploadService;

    @BeforeEach
    void setUp() {
        fileUploadService = new FileUploadService();
        fileUploadService.uploadDir = tempDir.toString();
    }

    @Test
    void uploadBase64FileAcceptsValidPngAndDeletesSafely() {
        String storedPath = fileUploadService.uploadBase64File(VALID_PNG_BASE64, "cover.png", "books");

        assertTrue(storedPath.startsWith("books/"));
        Path savedFile = tempDir.resolve(storedPath);
        assertTrue(Files.exists(savedFile));

        fileUploadService.deleteFile(storedPath);
        assertFalse(Files.exists(savedFile));
    }

    @Test
    void uploadBase64FileRejectsFakeImagePayloadWithPngExtension() {
        String fakePayload = "data:image/png;base64," + Base64.getEncoder().encodeToString("<script>alert(1)</script>".getBytes());

        assertThrows(BusinessLogicException.class,
                () -> fileUploadService.uploadBase64File(fakePayload, "evil.png", "books"));
    }

    @Test
    void uploadBase64FileRejectsUnsupportedCategoryTraversal() {
        assertThrows(BusinessLogicException.class,
                () -> fileUploadService.uploadBase64File(VALID_PNG_BASE64, "cover.png", "../etc"));
    }

    @Test
    void deleteFileBlocksPathTraversalOutsideUploadRoot() throws Exception {
        Path outsideFile = tempDir.getParent().resolve("should-not-be-deleted-" + System.nanoTime() + ".txt");
        Files.writeString(outsideFile, "keep");
        try {
            assertThrows(BusinessLogicException.class,
                    () -> fileUploadService.deleteFile("../" + outsideFile.getFileName()));
            assertTrue(Files.exists(outsideFile));
        } finally {
            Files.deleteIfExists(outsideFile);
        }
    }

    @Test
    void resolveReadableFileReturnsSavedImageAndBlocksTraversal() {
        String storedPath = fileUploadService.uploadBase64File(VALID_PNG_BASE64, "cover.png", "books");
        String fileName = storedPath.substring("books/".length());

        assertTrue(fileUploadService.resolveReadableFile("books", fileName).isPresent());
        assertFalse(fileUploadService.resolveReadableFile("books", "../secret.png").isPresent());
        assertFalse(fileUploadService.resolveReadableFile("unknown", fileName).isPresent());
        assertFalse(fileUploadService.resolveReadableFile("books", "evil.sh").isPresent());
    }
}
