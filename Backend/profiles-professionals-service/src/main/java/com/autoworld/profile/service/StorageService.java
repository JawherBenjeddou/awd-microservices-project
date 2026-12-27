package com.autoworld.profile.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Objects;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import com.autoworld.profile.exception.ApiException;

/** Stores verification documents on disk (docker volume "uploads"). */
@Service
public class StorageService {

    private final Path root;

    public StorageService(@Value("${autoworld.upload-dir}") String uploadDir) {
        this.root = Paths.get(uploadDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot create upload directory " + root, e);
        }
    }

    /** @return path relative to the upload root (stored in DocumentVerification.cheminStockage) */
    public String store(Long proId, MultipartFile file) {
        String original = StringUtils.cleanPath(Objects.requireNonNullElse(file.getOriginalFilename(), "document"));
        String safeName = original.replaceAll("[^A-Za-z0-9._-]", "_");
        try {
            Path dir = root.resolve("pros").resolve(String.valueOf(proId));
            Files.createDirectories(dir);
            Path target = dir.resolve(UUID.randomUUID() + "-" + safeName).normalize();
            if (!target.startsWith(root)) {
                throw ApiException.badRequest("Nom de fichier invalide");
            }
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return root.relativize(target).toString();
        } catch (IOException e) {
            throw new UncheckedIOException("Échec de l'enregistrement du fichier", e);
        }
    }

    public Resource load(String relativePath) {
        Path file = root.resolve(relativePath).normalize();
        if (!file.startsWith(root) || !Files.exists(file)) {
            throw ApiException.notFound("Fichier introuvable");
        }
        return new FileSystemResource(file);
    }
}
