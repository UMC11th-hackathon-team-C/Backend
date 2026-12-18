package com.muldeum.backend.mission.infra;

import com.muldeum.backend.global.exception.BusinessException;
import com.muldeum.backend.global.exception.ErrorCode;
import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

// EC2 IAM Role 기반으로 S3 업로드·삭제 및 Presigned GET URL을 발급하는 저장소 구현체
@Component
@ConditionalOnProperty(name = "app.aws.enabled", havingValue = "true")
public class AwsS3PhotoStorage implements PhotoStorage {

    private static final Logger log = LoggerFactory.getLogger(AwsS3PhotoStorage.class);

    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final String bucket;
    private final Duration presignDuration;

    public AwsS3PhotoStorage(
            @Value("${app.aws.region}") String region,
            @Value("${app.aws.s3.bucket}") String bucket,
            @Value("${app.aws.s3.presign-minutes:60}") long presignMinutes) {
        Region awsRegion = Region.of(region);
        DefaultCredentialsProvider credentials = DefaultCredentialsProvider.create();
        this.s3Client = S3Client.builder()
                .region(awsRegion)
                .credentialsProvider(credentials)
                .build();
        this.s3Presigner = S3Presigner.builder()
                .region(awsRegion)
                .credentialsProvider(credentials)
                .build();
        this.bucket = bucket;
        this.presignDuration = Duration.ofMinutes(presignMinutes);
    }

    @Override
    public String uploadMissionPhoto(Long userId, Long missionId, byte[] imageBytes, String contentType) {
        String ext = "image/png".equalsIgnoreCase(contentType) ? "png" : "jpg";
        String objectKey = "missions/" + userId + "/" + missionId + "_" + UUID.randomUUID() + "." + ext;
        try {
            PutObjectRequest request = PutObjectRequest.builder()
                    .bucket(bucket)
                    .key(objectKey)
                    .contentType(contentType)
                    .build();
            s3Client.putObject(request, RequestBody.fromBytes(imageBytes));
            return objectKey;
        } catch (SdkException e) {
            log.error("S3 사진 업로드 실패. bucket={}, key={}, message={}", bucket, objectKey, e.getMessage(), e);
            throw new BusinessException(ErrorCode.EXTERNAL_AWS_ERROR);
        }
    }

    @Override
    public void deletePhoto(String storedKey) {
        if (storedKey == null || storedKey.isBlank()
                || storedKey.startsWith("http://") || storedKey.startsWith("https://")) {
            return;
        }
        try {
            DeleteObjectRequest request = DeleteObjectRequest.builder()
                    .bucket(bucket)
                    .key(storedKey)
                    .build();
            s3Client.deleteObject(request);
        } catch (SdkException e) {
            log.error("S3 사진 삭제 실패. bucket={}, key={}, message={}", bucket, storedKey, e.getMessage(), e);
            throw new BusinessException(ErrorCode.EXTERNAL_AWS_ERROR);
        }
    }

    @Override
    public String resolvePhotoUrl(String storedKey) {
        if (storedKey == null || storedKey.isBlank()) {
            return null;
        }
        if (storedKey.startsWith("http://") || storedKey.startsWith("https://")) {
            return storedKey;
        }
        try {
            GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                    .bucket(bucket)
                    .key(storedKey)
                    .build();
            GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                    .signatureDuration(presignDuration)
                    .getObjectRequest(getObjectRequest)
                    .build();
            return s3Presigner.presignGetObject(presignRequest).url().toString();
        } catch (SdkException e) {
            log.error("S3 Presigned URL 발급 실패. bucket={}, key={}, message={}", bucket, storedKey, e.getMessage(), e);
            throw new BusinessException(ErrorCode.EXTERNAL_AWS_ERROR);
        }
    }

    @PreDestroy
    public void close() {
        s3Presigner.close();
        s3Client.close();
    }
}
