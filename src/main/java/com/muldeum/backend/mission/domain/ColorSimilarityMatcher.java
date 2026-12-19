package com.muldeum.backend.mission.domain;

import com.muldeum.backend.color.domain.DefaultColorPalette;
import com.muldeum.backend.mission.infra.DominantColor;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

// 추출된 대표색 5개와 목표 색의 '현실 사물 기준 HSV 범위'를 대조해 인증 성공 여부를 판정
@Component
public class ColorSimilarityMatcher {

    private final double minPixelPercent;

    public ColorSimilarityMatcher(
            @Value("${app.rekognition.min-pixel-percent:5.0}") double minPixelPercent) {
        this.minPixelPercent = minPixelPercent;
    }

    public MatchResult evaluate(String targetHexCode, List<DominantColor> dominantColors) {
        if (dominantColors == null || dominantColors.isEmpty()) {
            return new MatchResult(false, null, 0.0, null);
        }

        DefaultColorPalette palette = DefaultColorPalette.findByHexCode(targetHexCode).orElse(null);
        if (palette == null) {
            return new MatchResult(false, null, 0.0, null);
        }

        Integer bestMatchedIndex = null;
        double bestMatchedScore = -1.0;
        double bestMatchedPercent = -1.0;
        String bestMatchedHex = null;

        double bestFailedScore = 0.0;

        for (int i = 0; i < dominantColors.size(); i++) {
            DominantColor dominant = dominantColors.get(i);
            double[] hsv = rgbToHsv(dominant.red(), dominant.green(), dominant.blue());
            double h = hsv[0];
            double s = hsv[1];
            double v = hsv[2];

            boolean meetsPixelThreshold = dominant.pixelPercent() >= minPixelPercent;
            boolean colorMatches = matchesPalette(palette, h, s, v);

            if (meetsPixelThreshold && colorMatches) {
                double score = calculatePassScore(palette, h, s, v);
                if (score > bestMatchedScore
                        || (score == bestMatchedScore && dominant.pixelPercent() > bestMatchedPercent)) {
                    bestMatchedScore = score;
                    bestMatchedPercent = dominant.pixelPercent();
                    bestMatchedIndex = i + 1; // 프론트 표시용 1-based 인덱스 ("두 번째 색...")
                    bestMatchedHex = dominant.hexCode();
                }
            } else {
                double nearScore = calculateFailScore(palette, h, s, v);
                if (nearScore > bestFailedScore) {
                    bestFailedScore = nearScore;
                }
            }
        }

        if (bestMatchedIndex != null) {
            return new MatchResult(true, bestMatchedIndex, roundOneDecimal(bestMatchedScore), bestMatchedHex);
        }
        return new MatchResult(false, null, roundOneDecimal(bestFailedScore), null);
    }

    private boolean matchesPalette(DefaultColorPalette palette, double h, double s, double v) {
        if (palette.isAchromatic()) {
            // 무채색(회색 1·2): 낮은 채도와 지정된 명도 구간에 들어오는지 확인
            return s <= palette.getSaturationBound()
                    && v >= palette.getMinValue()
                    && v <= palette.getMaxValue();
        }
        // 유채색(빨강~분홍): 원형 색상환 Hue 차이 + 최소 채도 + 명도 구간 확인
        double hueDiff = circularHueDiff(h, palette.getHueCenter());
        return hueDiff <= palette.getHueTolerance()
                && s >= palette.getSaturationBound()
                && v >= palette.getMinValue()
                && v <= palette.getMaxValue();
    }

    private double calculatePassScore(DefaultColorPalette palette, double h, double s, double v) {
        if (palette.isAchromatic()) {
            double halfRange = Math.max(0.01, (palette.getMaxValue() - palette.getMinValue()) / 2.0);
            double vRatio = Math.min(1.0, Math.abs(v - palette.getTargetValue()) / halfRange);
            double sRatio = Math.min(1.0, s / Math.max(0.01, palette.getSaturationBound()));
            double score = 100.0 - (vRatio * 20.0 + sRatio * 10.0);
            return clamp(score, 70.0, 100.0);
        }
        double hueDiff = circularHueDiff(h, palette.getHueCenter());
        double hueRatio = Math.min(1.0, hueDiff / Math.max(1.0, palette.getHueTolerance()));
        double satPenalty = Math.max(0.0, 0.5 - s) * 10.0;
        double score = 100.0 - (hueRatio * 25.0) - satPenalty;
        return clamp(score, 70.0, 100.0);
    }

    private double calculateFailScore(DefaultColorPalette palette, double h, double s, double v) {
        if (palette.isAchromatic()) {
            double satDistance = Math.max(0.0, s - palette.getSaturationBound());
            double valDistance = Math.abs(v - palette.getTargetValue());
            double penalty = satDistance * 80.0 + valDistance * 70.0;
            return clamp(69.0 - penalty, 0.0, 69.9);
        }
        double hueDiff = circularHueDiff(h, palette.getHueCenter());
        double hueScore = Math.max(0.0, 1.0 - (hueDiff / 180.0)) * 69.0;
        if (s < palette.getSaturationBound()) {
            hueScore *= (s / Math.max(0.01, palette.getSaturationBound()));
        }
        return clamp(hueScore, 0.0, 69.9);
    }

    private double circularHueDiff(double h1, double h2) {
        double diff = Math.abs(h1 - h2);
        return diff > 180.0 ? 360.0 - diff : diff;
    }

    // RGB(0~255) -> HSV(H: 0~360, S: 0~1, V: 0~1) 변환
    static double[] rgbToHsv(int red, int green, int blue) {
        double r = red / 255.0;
        double g = green / 255.0;
        double b = blue / 255.0;

        double max = Math.max(r, Math.max(g, b));
        double min = Math.min(r, Math.min(g, b));
        double delta = max - min;

        double h;
        if (delta == 0.0) {
            h = 0.0;
        } else if (max == r) {
            h = 60.0 * (((g - b) / delta) % 6.0);
        } else if (max == g) {
            h = 60.0 * (((b - r) / delta) + 2.0);
        } else {
            h = 60.0 * (((r - g) / delta) + 4.0);
        }
        if (h < 0.0) {
            h += 360.0;
        }

        double s = max == 0.0 ? 0.0 : delta / max;
        double v = max;
        return new double[]{h, s, v};
    }

    private double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private double roundOneDecimal(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    public record MatchResult(
            boolean verified,
            Integer matchedIndex,
            double similarityScore,
            String matchedHexCode) {
    }
}
