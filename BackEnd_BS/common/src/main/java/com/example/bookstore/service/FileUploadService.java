package com.example.bookstore.service;

import com.example.bookstore.exception.BusinessLogicException;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.resteasy.reactive.multipart.FileUpload;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Base64;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@ApplicationScoped
public class FileUploadService {

    @ConfigProperty(name = "file.upload-dir", defaultValue = "uploads")
    String uploadDir = "uploads";

    private static final long MAX_FILE_SIZE = 5 * 1024 * 1024; // 5MB
    private static final int MAX_BASE64_LENGTH = (int) (((MAX_FILE_SIZE + 2) / 3) * 4) + 1024;
    private static final String[] ALLOWED_EXTENSIONS = {"jpg", "jpeg", "png", "gif", "webp"};
    private static final Set<String> ALLOWED_CATEGORIES = Set.of("books", "banners", "avatars", "categories");

    /**
     * Upload a file and return the file path.
     *
     * @param file     the file to upload
     * @param category category of the file ("books", "banners", "avatars", "categories")
     * @return the relative path of the uploaded file
     */
    public String uploadFile(FileUpload file, String category) {
        String normalizedCategory = validateCategory(category);
        if (file == null || file.size() == 0) {
            throw new BusinessLogicException("File cannot be empty");
        }

        if (file.size() > MAX_FILE_SIZE) {
            throw new BusinessLogicException("File size exceeds maximum limit of 5MB");
        }

        String originalFileName = file.fileName();
        if (originalFileName == null || originalFileName.isBlank()) {
            throw new BusinessLogicException("Invalid file name");
        }

        String fileExtension = extractExtensionFromFileName(originalFileName);
        if (fileExtension == null || !isAllowedExtension(fileExtension)) {
            throw new BusinessLogicException("File type not allowed. Allowed types: " + String.join(", ", ALLOWED_EXTENSIONS));
        }

        try {
            byte[] fileBytes = Files.readAllBytes(file.uploadedFile());
            if (fileBytes.length == 0) {
                throw new BusinessLogicException("File cannot be empty");
            }
            if (fileBytes.length > MAX_FILE_SIZE) {
                throw new BusinessLogicException("File size exceeds maximum limit of 5MB");
            }
            validateImageContent(fileBytes, fileExtension);

            Path uploadRoot = resolveUploadRoot();
            Path categoryPath = resolveContainedPath(uploadRoot, normalizedCategory);
            Files.createDirectories(categoryPath);

            String uniqueFileName = UUID.randomUUID() + "." + fileExtension;
            Path targetPath = resolveContainedPath(categoryPath, uniqueFileName);
            Files.write(targetPath, fileBytes);

            return "uploads/" + normalizedCategory + "/" + uniqueFileName;
        } catch (IOException e) {
            throw new BusinessLogicException("Failed to upload file: " + e.getMessage(), e);
        }
    }

    public String uploadBase64File(String base64Data, String requestedFileName, String category) {
        String normalizedCategory = validateCategory(category);
        if (base64Data == null || base64Data.isBlank()) {
            throw new BusinessLogicException("Cover image data cannot be empty");
        }
        if (requestedFileName == null || requestedFileName.isBlank()) {
            throw new BusinessLogicException("File name is required");
        }

        String[] parts = base64Data.split(",", 2);
        if (parts.length != 2) {
            throw new BusinessLogicException("Invalid base64 image data");
        }

        String metadata = parts[0];
        String encodedData = parts[1].replaceAll("\\s+", "");
        if (encodedData.isEmpty()) {
            throw new BusinessLogicException("Cover image data cannot be empty");
        }
        if (encodedData.length() > MAX_BASE64_LENGTH) {
            throw new BusinessLogicException("File size exceeds maximum limit of 5MB");
        }

        String fileExtension = extractExtensionFromMetadata(metadata);
        if (fileExtension == null) {
            fileExtension = extractExtensionFromFileName(requestedFileName);
        }
        if (fileExtension == null || !isAllowedExtension(fileExtension)) {
            throw new BusinessLogicException("File type not allowed. Allowed types: " + String.join(", ", ALLOWED_EXTENSIONS));
        }

        String sanitizedFileName = sanitizeFileName(requestedFileName);
        String uniqueFileName = UUID.randomUUID() + "-" + sanitizedFileName;
        if (!uniqueFileName.toLowerCase(Locale.ROOT).endsWith("." + fileExtension)) {
            uniqueFileName = uniqueFileName + "." + fileExtension;
        }

        try {
            byte[] decodedBytes = Base64.getDecoder().decode(encodedData);
            if (decodedBytes.length == 0) {
                throw new BusinessLogicException("Cover image data cannot be empty");
            }
            if (decodedBytes.length > MAX_FILE_SIZE) {
                throw new BusinessLogicException("File size exceeds maximum limit of 5MB");
            }
            validateImageContent(decodedBytes, fileExtension);

            Path uploadRoot = resolveUploadRoot();
            Path categoryPath = resolveContainedPath(uploadRoot, normalizedCategory);
            Files.createDirectories(categoryPath);
            Path targetPath = resolveContainedPath(categoryPath, uniqueFileName);
            Files.write(targetPath, decodedBytes);

            return normalizedCategory + "/" + uniqueFileName;
        } catch (IllegalArgumentException e) {
            throw new BusinessLogicException("Invalid base64 image data", e);
        } catch (IOException e) {
            throw new BusinessLogicException("Failed to upload file: " + e.getMessage(), e);
        }
    }

    /**
     * Delete a file safely within the upload root directory.
     *
     * @param filePath the relative path of the file to delete
     */
    public void deleteFile(String filePath) {
        if (filePath == null || filePath.isBlank()) {
            return;
        }
        if (filePath.indexOf('\0') >= 0) {
            throw new BusinessLogicException("Invalid file path");
        }

        String normalizedInput = filePath.replace('\\', '/').trim();
        while (normalizedInput.startsWith("/")) {
            normalizedInput = normalizedInput.substring(1);
        }
        if (normalizedInput.startsWith("uploads/")) {
            normalizedInput = normalizedInput.substring("uploads/".length());
        }
        if (normalizedInput.isBlank()) {
            throw new BusinessLogicException("Invalid file path");
        }

        try {
            Path uploadRoot = resolveUploadRoot();
            Path targetPath = resolveContainedPath(uploadRoot, normalizedInput);
            if (targetPath.equals(uploadRoot)) {
                throw new BusinessLogicException("Invalid file path");
            }
            Files.deleteIfExists(targetPath);
        } catch (IOException e) {
            throw new BusinessLogicException("Failed to delete file: " + e.getMessage(), e);
        }
    }

    public Optional<Path> resolveReadableFile(String category, String fileName) {
        if (category == null || category.isBlank() || fileName == null || fileName.isBlank()) {
            return Optional.empty();
        }
        String normalizedCategory = category.trim().toLowerCase(Locale.ROOT);
        if (!ALLOWED_CATEGORIES.contains(normalizedCategory)) {
            return Optional.empty();
        }
        if (fileName.contains("/") || fileName.contains("\\") || fileName.contains("..") || fileName.indexOf('\0') >= 0) {
            return Optional.empty();
        }
        String extension = extractExtensionFromFileName(fileName);
        if (extension == null || !isAllowedExtension(extension)) {
            return Optional.empty();
        }
        try {
            Path uploadRoot = resolveUploadRoot();
            Path categoryPath = resolveContainedPath(uploadRoot, normalizedCategory);
            Path targetPath = resolveContainedPath(categoryPath, fileName);
            if (!Files.isRegularFile(targetPath) || Files.isSymbolicLink(targetPath) || !Files.isReadable(targetPath)) {
                return Optional.empty();
            }
            return Optional.of(targetPath);
        } catch (BusinessLogicException ex) {
            return Optional.empty();
        }
    }

    public String detectMediaType(Path path) {
        String extension = extractExtensionFromFileName(path.getFileName().toString());
        if (extension == null) {
            return "application/octet-stream";
        }
        return switch (extension.toLowerCase(Locale.ROOT)) {
            case "jpg", "jpeg" -> "image/jpeg";
            case "png" -> "image/png";
            case "gif" -> "image/gif";
            case "webp" -> "image/webp";
            default -> "application/octet-stream";
        };
    }

    private String validateCategory(String category) {
        if (category == null || category.isBlank()) {
            throw new BusinessLogicException("Invalid upload category");
        }
        String normalized = category.trim().toLowerCase(Locale.ROOT);
        if (!ALLOWED_CATEGORIES.contains(normalized)) {
            throw new BusinessLogicException("Unsupported upload category: " + category);
        }
        return normalized;
    }

    private Path resolveUploadRoot() {
        return Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    private Path resolveContainedPath(Path root, String relative) {
        if (relative == null || relative.isBlank() || relative.indexOf('\0') >= 0) {
            throw new BusinessLogicException("Invalid file path");
        }
        Path resolved = root.resolve(relative).normalize();
        if (!resolved.startsWith(root)) {
            throw new BusinessLogicException("Invalid file path");
        }
        return resolved;
    }

    private void validateImageContent(byte[] bytes, String expectedExtension) {
        String detectedType = detectImageFormat(bytes);
        if (detectedType == null) {
            throw new BusinessLogicException("Invalid image content");
        }
        boolean matches = switch (expectedExtension.toLowerCase(Locale.ROOT)) {
            case "jpg", "jpeg" -> "jpeg".equals(detectedType);
            case "png" -> "png".equals(detectedType);
            case "gif" -> "gif".equals(detectedType);
            case "webp" -> "webp".equals(detectedType);
            default -> false;
        };
        if (!matches) {
            throw new BusinessLogicException("File content does not match extension: " + expectedExtension);
        }
    }

    private String detectImageFormat(byte[] bytes) {
        if (bytes == null || bytes.length < 3) {
            return null;
        }
        // JPEG: FF D8 FF
        if ((bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF) {
            return "jpeg";
        }
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (bytes.length >= 8
                && (bytes[0] & 0xFF) == 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47
                && bytes[4] == 0x0D && bytes[5] == 0x0A && bytes[6] == 0x1A && bytes[7] == 0x0A) {
            return "png";
        }
        // GIF: GIF87a or GIF89a
        if (bytes.length >= 6) {
            String header6 = new String(bytes, 0, 6, StandardCharsets.US_ASCII);
            if ("GIF87a".equals(header6) || "GIF89a".equals(header6)) {
                return "gif";
            }
        }
        // WEBP: RIFF....WEBP
        if (bytes.length >= 12) {
            String riff = new String(bytes, 0, 4, StandardCharsets.US_ASCII);
            String webp = new String(bytes, 8, 4, StandardCharsets.US_ASCII);
            if ("RIFF".equals(riff) && "WEBP".equals(webp)) {
                return "webp";
            }
        }
        return null;
    }

    private String extractExtensionFromMetadata(String metadata) {
        if (metadata == null || !metadata.contains("data:") || !metadata.contains(";base64")) {
            return null;
        }
        int slashIndex = metadata.indexOf('/');
        int semicolonIndex = metadata.indexOf(';');
        if (slashIndex < 0 || semicolonIndex < 0 || semicolonIndex <= slashIndex + 1) {
            return null;
        }
        return metadata.substring(slashIndex + 1, semicolonIndex).toLowerCase(Locale.ROOT);
    }

    private String extractExtensionFromFileName(String fileName) {
        int dotIndex = fileName.lastIndexOf('.');
        if (dotIndex <= 0 || dotIndex >= fileName.length() - 1) {
            return null;
        }
        return fileName.substring(dotIndex + 1).toLowerCase(Locale.ROOT);
    }

    private String sanitizeFileName(String fileName) {
        String baseName = Paths.get(fileName).getFileName().toString();
        String sanitized = baseName.replaceAll("[^a-zA-Z0-9_\\.-]", "_");
        return sanitized.replaceAll("\\.{2,}", "_");
    }

    private boolean isAllowedExtension(String extension) {
        for (String allowed : ALLOWED_EXTENSIONS) {
            if (allowed.equalsIgnoreCase(extension)) {
                return true;
            }
        }
        return false;
    }
}
