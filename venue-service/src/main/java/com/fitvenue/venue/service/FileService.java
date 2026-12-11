package com.fitvenue.venue.service;

import com.fitvenue.common.exception.BusinessException;
import com.fitvenue.common.result.ErrorCode;
import io.minio.BucketExistsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 文件服务：场馆图片上传到 MinIO，返回可公开访问的 URL
 */
@Slf4j
@Service
public class FileService {

    /** 允许的图片扩展名到固定安全 MIME 映射（不信任客户端 Content-Type，防止存储型 XSS） */
    private static final Map<String, String> EXT_MIME = Map.of(
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg",
            "png", "image/png",
            "webp", "image/webp"
    );

    /** 最大 10MB（与 multipart 配置一致） */
    private static final long MAX_SIZE_BYTES = 10L * 1024 * 1024;

    /** MinIO 服务地址，如 http://localhost:9000 */
    @Value("${minio.endpoint}")
    private String endpoint;

    /** MinIO 访问账号 */
    @Value("${minio.access-key}")
    private String accessKey;

    /** MinIO 访问密钥 */
    @Value("${minio.secret-key}")
    private String secretKey;

    /** 图片桶名 */
    @Value("${minio.bucket}")
    private String bucket;

    /** MinIO 客户端（init 构建后只读使用，线程安全） */
    private MinioClient minioClient;

    /**
     * 构建 MinIO 客户端：配置注入完成后执行一次；
     * 此时只建客户端不连服务端，连接问题延迟到首次上传时暴露
     */
    @PostConstruct
    public void init() {
        minioClient = MinioClient.builder()
                .endpoint(endpoint)
                .credentials(accessKey, secretKey)
                .build();
    }

    /**
     * 上传场馆图片：校验格式/大小 → 对象名 venue/{venueId}/{uuid}.{ext} → putObject → 返回 URL
     */
    public String upload(Long venueId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "请选择要上传的图片");
        }
        if (file.getSize() > MAX_SIZE_BYTES) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "图片大小不能超过 10MB");
        }
        String originalFilename = file.getOriginalFilename();
        String ext = originalFilename != null && originalFilename.contains(".")
                ? originalFilename.substring(originalFilename.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT)
                : "";
        String contentType = EXT_MIME.get(ext);
        if (contentType == null) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "仅支持 jpg/jpeg/png/webp 格式图片");
        }
        ensureBucket();
        String object = "venue/" + venueId + "/" + UUID.randomUUID().toString().replace("-", "") + "." + ext;
        try (InputStream in = file.getInputStream()) {
            minioClient.putObject(PutObjectArgs.builder()
                    .bucket(bucket)
                    .object(object)
                    .stream(in, file.getSize(), -1)
                    .contentType(contentType)
                    .build());
        } catch (Exception e) {
            log.error("MinIO 上传失败 venueId={}, object={}", venueId, object, e);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "图片上传失败，请稍后重试");
        }
        String baseUrl = endpoint.endsWith("/") ? endpoint.substring(0, endpoint.length() - 1) : endpoint;
        String url = baseUrl + "/" + bucket + "/" + object;
        log.info("场馆图片上传成功 venueId={}, url={}", venueId, url);
        return url;
    }

    /** 桶不存在时创建（docker 初始化一般已建好，此处兜底；失败仅告警，putObject 时会再暴露错误） */
    private void ensureBucket() {
        try {
            boolean exists = minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucket).build());
            if (!exists) {
                minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
                log.info("MinIO 桶不存在，已创建 bucket={}", bucket);
            }
        } catch (Exception e) {
            log.warn("检查/创建 MinIO 桶失败 bucket={}", bucket, e);
        }
    }
}