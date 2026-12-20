package com.muldeum.backend.mission.infra;

import com.muldeum.backend.global.exception.BusinessException;
import com.muldeum.backend.global.exception.ErrorCode;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

// AWS 권한이 없는 로컬 환경에서 전체 이미지와 중앙 50% 가이드 영역(전경)의 대표색을 추출하는 구현체
@Component
@ConditionalOnProperty(name = "app.aws.enabled", havingValue = "false", matchIfMissing = true)
public class LocalImageColorAnalyzer implements ColorAnalyzer {

    private final int maxDominantColors;

    public LocalImageColorAnalyzer(
            @Value("${app.rekognition.max-dominant-colors:10}") int maxDominantColors) {
        this.maxDominantColors = maxDominantColors;
    }

    @Override
    public ColorAnalysisResult analyze(byte[] imageBytes) {
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(imageBytes));
            if (image == null) {
                throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
            }
            int width = image.getWidth();
            int height = image.getHeight();

            List<DominantColor> dominant = extractRegion(image, 0, 0, width, height);

            // 중앙 50% 영역을 전경(카메라 가이드 영역)으로 추출 (초소형 이미지 경계 방어 포함)
            int startX = width / 4;
            int endX = Math.max(startX + 1, width - width / 4);
            int startY = height / 4;
            int endY = Math.max(startY + 1, height - height / 4);
            List<DominantColor> foreground = extractRegion(image, startX, startY, endX, endY);

            return new ColorAnalysisResult(dominant, foreground);
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
        }
    }

    private List<DominantColor> extractRegion(BufferedImage image, int startX, int startY, int endX, int endY) {
        int regionW = Math.max(1, endX - startX);
        int regionH = Math.max(1, endY - startY);
        int step = Math.max(1, Math.min(regionW, regionH) / 64);

        // 버킷(16단위)별 픽셀 수와 실제 RGB 합계를 누적해 양자화 왜곡 없이 평균 대표색 산출
        Map<Integer, Bucket> buckets = new HashMap<>();
        long totalSamples = 0;

        for (int y = startY; y < endY; y += step) {
            for (int x = startX; x < endX; x += step) {
                int rgb = image.getRGB(x, y);
                totalSamples++;
                int alpha = (rgb >>> 24) & 0xFF;
                // 완전 투명 픽셀의 숨은 RGB는 집계하지 않으며, 영역 전체를 분모로 유지합니다.
                if (alpha == 0) {
                    continue;
                }
                int r = (rgb >> 16) & 0xFF;
                int g = (rgb >> 8) & 0xFF;
                int b = rgb & 0xFF;
                // 반투명 픽셀은 흰 배경에 합성한 색으로 판정해 숨은 원색의 오인증을 막습니다.
                if (alpha < 255) {
                    r = compositeOnWhite(r, alpha);
                    g = compositeOnWhite(g, alpha);
                    b = compositeOnWhite(b, alpha);
                }
                int key = ((r / 16) << 8) | ((g / 16) << 4) | (b / 16);
                buckets.computeIfAbsent(key, k -> new Bucket()).add(r, g, b);
            }
        }

        long finalTotal = Math.max(1, totalSamples);
        return buckets.values().stream()
                .sorted(Comparator.comparingLong(Bucket::count).reversed())
                .limit(maxDominantColors)
                .map(bucket -> {
                    int r = bucket.avgR();
                    int g = bucket.avgG();
                    int b = bucket.avgB();
                    String hex = String.format("#%02X%02X%02X", r, g, b);
                    double percent = (bucket.count() * 100.0) / finalTotal;
                    return new DominantColor(hex, r, g, b, percent);
                })
                .toList();
    }

    private static int compositeOnWhite(int channel, int alpha) {
        return (channel * alpha + 255 * (255 - alpha) + 127) / 255;
    }

    private static final class Bucket {
        private long count;
        private long sumR;
        private long sumG;
        private long sumB;

        void add(int r, int g, int b) {
            count++;
            sumR += r;
            sumG += g;
            sumB += b;
        }

        long count() {
            return count;
        }

        int avgR() {
            return (int) Math.round((double) sumR / count);
        }

        int avgG() {
            return (int) Math.round((double) sumG / count);
        }

        int avgB() {
            return (int) Math.round((double) sumB / count);
        }
    }
}
