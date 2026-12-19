package com.muldeum.backend.mission.domain;

import com.muldeum.backend.color.domain.DefaultColorPalette;
import com.muldeum.backend.mission.infra.ColorAnalysisResult;
import com.muldeum.backend.mission.infra.DominantColor;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

// 추출된 전체·전경(Foreground) 대표색과 목표 색의 '현실 사물 기준 HSV 범위'를 합산 대조해 인증 성공 여부를 판정
@Component
public class ColorSimilarityMatcher {

    private final double minPixelPercent;

    public ColorSimilarityMatcher(
            @Value("${app.rekognition.min-pixel-percent:2.0}") double minPixelPercent) {
        this.minPixelPercent = minPixelPercent;
    }

    public MatchResult evaluate(String targetHexCode, List<DominantColor> dominantColors) {
        return evaluate(targetHexCode, new ColorAnalysisResult(dominantColors, List.of()));
    }

    public MatchResult evaluate(String targetHexCode, ColorAnalysisResult analysis) {
        if (analysis == null) {
            return new MatchResult(false, null, 0.0, null, false);
        }
        DefaultColorPalette palette = DefaultColorPalette.findByHexCode(targetHexCode).orElse(null);
        if (palette == null) {
            return new MatchResult(false, null, 0.0, null, false);
        }

        // 1차: 전체 대표색(최대 10개) 기준 동일 목표색 HSV 범위 픽셀 비율 합산 판정
        MatchResult dominantResult = evaluateList(palette, analysis.dominantColors(), false);
        if (dominantResult.verified()) {
            return dominantResult;
        }

        // 2차: 배경이 복잡한 사진을 위해 AI 분리 전경(Foreground) 대표색 기준 합산 판정
        MatchResult foregroundResult = evaluateList(palette, analysis.foregroundColors(), true);
        if (foregroundResult.verified()) {
            return foregroundResult;
        }

        double bestFailScore = Math.max(dominantResult.similarityScore(), foregroundResult.similarityScore());
        return new MatchResult(false, null, roundOneDecimal(bestFailScore), null, false);
    }

    private MatchResult evaluateList(
            DefaultColorPalette palette,
            List<DominantColor> colors,
            boolean fromForeground) {
        if (colors == null || colors.isEmpty()) {
            return new MatchResult(false, null, 0.0, null, fromForeground);
        }

        double matchedPercentSum = 0.0;
        Integer bestMatchedIndex = null;
        double bestMatchedScore = -1.0;
        double bestMatchedPercent = -1.0;
        String bestMatchedHex = null;

        double bestFailedScore = 0.0;

        for (int i = 0; i < colors.size(); i++) {
            DominantColor dominant = colors.get(i);
            if (dominant == null) {
                continue;
            }
            double[] hsv = rgbToHsv(dominant.red(), dominant.green(), dominant.blue());
            double h = hsv[0];
            double s = hsv[1];
            double v = hsv[2];

            if (matchesPalette(palette, h, s, v)) {
                double percent = Math.max(0.0, dominant.pixelPercent());
                matchedPercentSum += percent;

                double score = calculatePassScore(palette, h, s, v);
                if (score > bestMatchedScore
                        || (score == bestMatchedScore && percent > bestMatchedPercent)) {
                    bestMatchedScore = score;
                    bestMatchedPercent = percent;
                    bestMatchedIndex = fromForeground ? null : (i + 1);
                    bestMatchedHex = dominant.hexCode();
                }
            } else {
                double nearScore = calculateFailScore(palette, h, s, v);
                if (nearScore > bestFailedScore) {
                    bestFailedScore = nearScore;
                }
            }
        }

        // 동일 목표색 HSV 범위를 만족하는 대표색들의 합산 비중이 minPixelPercent 이상이면 통과
        if (bestMatchedHex != null && matchedPercentSum >= minPixelPercent) {
            return new MatchResult(
                    true,
                    bestMatchedIndex,
                    roundOneDecimal(bestMatchedScore),
                    bestMatchedHex,
                    fromForeground);
        }

        // 색상은 맞았으나 합산 비중이 부족한 경우에도 실패 점수를 69.9 이하로 일관되게 계산
        double failScore = bestMatchedHex != null
                ? Math.max(bestFailedScore, Math.min(69.5, (matchedPercentSum / Math.max(0.1, minPixelPercent)) * 69.0))
                : bestFailedScore;
        return new MatchResult(false, null, roundOneDecimal(failScore), null, fromForeground);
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
            String matchedHexCode,
            boolean matchedFromForeground) {
    }
}
