package com.medaxis.circulars;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@CrossOrigin(origins = {"https://ksnrd.github.io", "http://localhost:5500", "http://127.0.0.1:5500"})
@RequestMapping("/api/circulars")
public class CircularController {

    private static final long MAX_IMAGE_SIZE = 5L * 1024 * 1024;
    private static final Map<String, String> IMAGE_EXTENSIONS = Map.of(
        "image/png", ".png",
        "image/jpeg", ".jpg",
        "image/webp", ".webp",
        "image/gif", ".gif"
    );

    private final JdbcTemplate jdbc;
    private final Path storageDirectory;

    public CircularController(
            JdbcTemplate jdbc,
            @Value("${medaxis.storage.circulars-dir:./uploads/circulars}") String storageDirectory) {
        this.jdbc = jdbc;
        this.storageDirectory = Path.of(storageDirectory).toAbsolutePath().normalize();
    }

    @GetMapping
    public List<Map<String, Object>> list() {
        return jdbc.queryForList("""
            SELECT id, title, message, expiry_date, image_url, image_path,
                   created_by, is_active, created_at
            FROM circulars
            ORDER BY created_at DESC
            """);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, Object>> create(
            @RequestParam String title,
            @RequestParam String message,
            @RequestParam(required = false) String expiryDate,
            @RequestParam(required = false) String createdBy,
            @RequestParam(required = false) MultipartFile image) {

        String cleanTitle = title == null ? "" : title.trim();
        String cleanMessage = message == null ? "" : message.trim();
        if (cleanTitle.isEmpty() || cleanTitle.length() > 160) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Title is required and must be at most 160 characters.");
        }
        if (cleanMessage.isEmpty() || cleanMessage.length() > 5000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Notice details are required and must be at most 5000 characters.");
        }

        LocalDate expiry = null;
        if (expiryDate != null && !expiryDate.isBlank()) {
            try {
                expiry = LocalDate.parse(expiryDate);
            } catch (Exception ex) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Expiry date must use YYYY-MM-DD format.");
            }
        }

        String imagePath = null;
        String imageUrl = null;
        String imageContentType = null;
        Path savedFile = null;

        if (image != null && !image.isEmpty()) {
            imageContentType = image.getContentType();
            if (image.getSize() > MAX_IMAGE_SIZE) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Image must not exceed 5 MB.");
            }
            String extension = IMAGE_EXTENSIONS.get(imageContentType);
            if (extension == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only PNG, JPG, WEBP and GIF images are supported.");
            }
            imagePath = UUID.randomUUID() + extension;
            imageUrl = "/api/circulars/images/" + imagePath;
            savedFile = storageDirectory.resolve(imagePath).normalize();
            if (!savedFile.getParent().equals(storageDirectory)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid image path.");
            }
            try {
                Files.createDirectories(storageDirectory);
                Files.copy(image.getInputStream(), savedFile);
            } catch (IOException ex) {
                throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Unable to store circular image.");
            }
        }

        try {
            Map<String, Object> created = jdbc.queryForMap("""
                INSERT INTO circulars
                  (title, message, expiry_date, image_url, image_path, image_content_type, created_by, is_active)
                VALUES (?, ?, ?, ?, ?, ?, ?, TRUE)
                RETURNING id, title, message, expiry_date, image_url, image_path,
                          created_by, is_active, created_at
                """,
                cleanTitle, cleanMessage, expiry, imageUrl, imagePath, imageContentType,
                StringUtils.hasText(createdBy) ? createdBy.trim() : null);
            return ResponseEntity.status(HttpStatus.CREATED).body(created);
        } catch (RuntimeException ex) {
            if (savedFile != null) {
                try { Files.deleteIfExists(savedFile); } catch (IOException ignored) { }
            }
            throw ex;
        }
    }

    @GetMapping("/images/{fileName:.+}")
    public ResponseEntity<ByteArrayResource> image(@PathVariable String fileName) {
        if (fileName.contains("/") || fileName.contains("\\")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid image name.");
        }
        Map<String, Object> row = jdbc.query("""
            SELECT image_content_type FROM circulars WHERE image_path = ?
            """, rs -> rs.next() ? Map.of("contentType", rs.getString("image_content_type")) : null, fileName);
        if (row == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Circular image not found.");
        }
        Path file = storageDirectory.resolve(fileName).normalize();
        if (!file.getParent().equals(storageDirectory) || !Files.isRegularFile(file)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Circular image file not found.");
        }
        try {
            byte[] bytes = Files.readAllBytes(file);
            MediaType mediaType = MediaType.parseMediaType(String.valueOf(row.get("contentType")));
            return ResponseEntity.ok()
                .contentType(mediaType)
                .cacheControl(CacheControl.noCache())
                .header(HttpHeaders.X_CONTENT_TYPE_OPTIONS, "nosniff")
                .body(new ByteArrayResource(bytes));
        } catch (IOException | IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Unable to read circular image.");
        }
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        List<String> paths = jdbc.query(
            "SELECT image_path FROM circulars WHERE id = ?",
            (rs, rowNum) -> rs.getString("image_path"), id);
        if (paths.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Circular not found.");
        }
        jdbc.update("DELETE FROM circulars WHERE id = ?", id);
        String imagePath = paths.get(0);
        if (imagePath != null && !imagePath.contains("/") && !imagePath.contains("\\")) {
            try { Files.deleteIfExists(storageDirectory.resolve(imagePath).normalize()); }
            catch (IOException ignored) { }
        }
        return ResponseEntity.noContent().build();
    }
}
