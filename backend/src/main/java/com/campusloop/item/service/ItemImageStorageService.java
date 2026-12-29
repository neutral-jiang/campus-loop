package com.campusloop.item.service;

import com.campusloop.common.exception.BusinessException;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Set;
import java.util.UUID;

/**
 * 商品图片上传：校验类型与大小，落盘到外部目录，返回相对 URL。
 * 文件名由系统生成，不使用用户原始路径；图片不入库、不进 Git。
 */
@Service
public class ItemImageStorageService {

    private static final long MAX_SIZE_BYTES = 5L * 1024 * 1024;
    private static final Set<String> ALLOWED_EXT = Set.of("jpg", "jpeg", "png", "webp");
    private static final Set<String> ALLOWED_MIME = Set.of("image/jpeg", "image/png", "image/webp");

    @Value("${campus-loop.upload.directory:./uploads}")
    private String uploadDirectory;

    private Path rootPath;

    @PostConstruct
    void init() throws IOException {
        this.rootPath = Paths.get(uploadDirectory).toAbsolutePath();
        Files.createDirectories(rootPath);
    }

    /**
     * 保存上传图片，返回对外相对 URL（如 /uploads/2026/12/uuid.webp）。
     */
    public String store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw BusinessException.badRequest("上传图片为空");
        }
        if (file.getSize() > MAX_SIZE_BYTES) {
            throw BusinessException.badRequest("单张图片不超过 5MB");
        }
        String original = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        String ext = extension(original);
        String mime = file.getContentType();
        if (!ALLOWED_EXT.contains(ext) || (mime != null && !ALLOWED_MIME.contains(mime))) {
            throw BusinessException.badRequest("图片仅支持 JPG/JPEG/PNG/WebP");
        }
        String dateDir = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy/MM"));
        Path targetDir = rootPath.resolve(dateDir);
        try {
            Files.createDirectories(targetDir);
            String fileName = UUID.randomUUID().toString().replace("-", "") + "." + ext;
            Path target = targetDir.resolve(fileName);
            Files.copy(file.getInputStream(), target);
            return "/uploads/" + dateDir + "/" + fileName;
        } catch (IOException e) {
            throw BusinessException.badRequest("图片保存失败，请稍后重试");
        }
    }

    private String extension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        if (dot < 0) {
            return "";
        }
        return fileName.substring(dot + 1).toLowerCase();
    }
}
