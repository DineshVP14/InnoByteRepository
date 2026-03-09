package com.hackathon.ai_code_generator.service;

import com.hackathon.ai_code_generator.dto.FileEntry;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

@Service
public class FileStorageService {
    private final Path rootLocation = Paths.get("./generated-code");

    public void saveFiles(List<FileEntry> files, String subDirectory) throws IOException {
        Path targetDirectory = this.rootLocation.resolve(subDirectory).toAbsolutePath().normalize();
        Files.createDirectories(targetDirectory);

        for (FileEntry file : files) {
            // 1. Trim filename to remove whitespace from AI.
            String filename = file.getFilename().trim();

            // 2. Basic security check for path traversal.
            if (filename.isEmpty() || filename.contains("..")) {
                throw new SecurityException("Invalid filename (potential path traversal): " + file.getFilename());
            }

            Path destinationFile = targetDirectory.resolve(filename).normalize();

            // 3. Ensure the resolved path is still inside the target directory.
            if (!destinationFile.startsWith(targetDirectory)) {
                throw new SecurityException("Invalid filename (resolves outside target directory): " + file.getFilename());
            }

            // 4. Create parent directories for the file.
            if (destinationFile.getParent() != null) {
                Files.createDirectories(destinationFile.getParent());
            }

            Files.write(destinationFile, file.getContent().getBytes());
        }
    }
}
