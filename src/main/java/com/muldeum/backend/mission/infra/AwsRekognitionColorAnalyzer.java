package com.muldeum.backend.mission.infra;

import com.muldeum.backend.global.exception.BusinessException;
import com.muldeum.backend.global.exception.ErrorCode;
import jakarta.annotation.PreDestroy;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.core.SdkBytes;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.rekognition.RekognitionClient;
import software.amazon.awssdk.services.rekognition.model.DetectLabelsFeatureName;
import software.amazon.awssdk.services.rekognition.model.DetectLabelsImagePropertiesSettings;
import software.amazon.awssdk.services.rekognition.model.DetectLabelsRequest;
import software.amazon.awssdk.services.rekognition.model.DetectLabelsResponse;
import software.amazon.awssdk.services.rekognition.model.DetectLabelsSettings;
import software.amazon.awssdk.services.rekognition.model.Image;

// EC2 IAM Role 기본 자격증명으로 Amazon Rekognition 대표색 5개를 추출하는 구현체
@Component
@ConditionalOnProperty(name = "app.aws.enabled", havingValue = "true")
public class AwsRekognitionColorAnalyzer implements ColorAnalyzer {

    private static final Logger log = LoggerFactory.getLogger(AwsRekognitionColorAnalyzer.class);

    private final RekognitionClient rekognitionClient;
    private final int maxDominantColors;

    public AwsRekognitionColorAnalyzer(
            @Value("${app.aws.region}") String region,
            @Value("${app.rekognition.max-dominant-colors:5}") int maxDominantColors) {
        this.rekognitionClient = RekognitionClient.builder()
                .region(Region.of(region))
                .credentialsProvider(DefaultCredentialsProvider.create())
                .build();
        this.maxDominantColors = maxDominantColors;
    }

    @Override
    public List<DominantColor> extractDominantColors(byte[] imageBytes) {
        try {
            DetectLabelsRequest request = DetectLabelsRequest.builder()
                    .image(Image.builder().bytes(SdkBytes.fromByteArray(imageBytes)).build())
                    .features(DetectLabelsFeatureName.IMAGE_PROPERTIES)
                    .settings(DetectLabelsSettings.builder()
                            .imageProperties(DetectLabelsImagePropertiesSettings.builder()
                                    .maxDominantColors(maxDominantColors)
                                    .build())
                            .build())
                    .build();

            DetectLabelsResponse response = rekognitionClient.detectLabels(request);
            if (response.imageProperties() == null || response.imageProperties().dominantColors() == null) {
                return List.of();
            }

            return response.imageProperties().dominantColors().stream()
                    .map(color -> {
                        String rawHex = color.hexCode() == null ? "#000000" : color.hexCode().trim();
                        String hex = rawHex.startsWith("#") ? rawHex.toUpperCase() : "#" + rawHex.toUpperCase();
                        int r = color.red() != null ? color.red() : 0;
                        int g = color.green() != null ? color.green() : 0;
                        int b = color.blue() != null ? color.blue() : 0;
                        double percent = color.pixelPercent() != null ? color.pixelPercent() : 0.0;
                        return new DominantColor(hex, r, g, b, percent);
                    })
                    .toList();
        } catch (SdkException e) {
            log.error("Amazon Rekognition 색상 추출 실패: {}", e.getMessage(), e);
            throw new BusinessException(ErrorCode.EXTERNAL_AWS_ERROR);
        }
    }

    @PreDestroy
    public void close() {
        rekognitionClient.close();
    }
}
