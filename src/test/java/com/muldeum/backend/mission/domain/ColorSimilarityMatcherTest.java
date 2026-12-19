package com.muldeum.backend.mission.domain;

import com.muldeum.backend.color.domain.DefaultColorPalette;
import com.muldeum.backend.mission.infra.ColorAnalysisResult;
import com.muldeum.backend.mission.infra.DominantColor;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ColorSimilarityMatcherTest {

    private final ColorSimilarityMatcher matcher = new ColorSimilarityMatcher(2.0);

    @Test
    void allDefaultPastelColorsPassTheirOwnRange() {
        for (DefaultColorPalette palette : DefaultColorPalette.values()) {
            int[] rgb = hexToRgb(palette.getHexCode());
            DominantColor dominant = new DominantColor(palette.getHexCode(), rgb[0], rgb[1], rgb[2], 35.0);

            ColorSimilarityMatcher.MatchResult result = matcher.evaluate(palette.getHexCode(), List.of(dominant));
            assertThat(result.verified())
                    .as("파스텔 원색 자체 통과 검증: %s (%s)", palette.getDisplayName(), palette.getHexCode())
                    .isTrue();
            assertThat(result.matchedIndex()).isEqualTo(1);
            assertThat(result.similarityScore()).isBetween(70.0, 100.0);
        }
    }

    @Test
    void realWorldObjectColorsMatchTargetPalette() {
        // 진한 빨간 사과(#D32F2F) -> 빨강(#FFA8A0) 통과
        var apple = new DominantColor("#D32F2F", 0xD3, 0x2F, 0x2F, 28.0);
        var bg = new DominantColor("#F5EFE6", 0xF5, 0xEF, 0xE6, 55.0);
        var redResult = matcher.evaluate("#FFA8A0", List.of(bg, apple));
        assertThat(redResult.verified()).isTrue();
        assertThat(redResult.matchedIndex()).isEqualTo(2);

        // 차콜 회색(#3A3A40) -> 회색 1(#8E8E96), 밝은 종이(#ECECEF) -> 회색 2(#E4E4E7)
        var charcoal = new DominantColor("#3A3A40", 0x3A, 0x3A, 0x40, 40.0);
        var paper = new DominantColor("#ECECEF", 0xEC, 0xEC, 0xEF, 40.0);
        assertThat(matcher.evaluate("#8E8E96", List.of(charcoal)).verified()).isTrue();
        assertThat(matcher.evaluate("#8E8E96", List.of(paper)).verified()).isFalse();
        assertThat(matcher.evaluate("#E4E4E7", List.of(paper)).verified()).isTrue();
        assertThat(matcher.evaluate("#E4E4E7", List.of(charcoal)).verified()).isFalse();

        // 네이비 코트(#1B2A4A) -> 남색(#B8A1E3), 연분홍(#FADADD) -> 분홍(#FFB4D5)
        var navyCoat = new DominantColor("#1B2A4A", 0x1B, 0x2A, 0x4A, 25.0);
        var babyPink = new DominantColor("#FADADD", 0xFA, 0xDA, 0xDD, 25.0);
        assertThat(matcher.evaluate("#B8A1E3", List.of(navyCoat)).verified()).isTrue();
        assertThat(matcher.evaluate("#FFB4D5", List.of(babyPink)).verified()).isTrue();
    }

    @Test
    void summedPixelPercentAcrossSameTargetRangePassesAndRejectsAtThreshold() {
        var blueBg = new DominantColor("#1E3A8A", 0x1E, 0x3A, 0x8A, 90.0);
        // 개별 버킷은 2% 미만이지만 빨강 계열 합산이 2.3% >= 2.0% -> 통과
        var red1 = new DominantColor("#D32F2F", 0xD3, 0x2F, 0x2F, 1.2);
        var red2 = new DominantColor("#E53935", 0xE5, 0x39, 0x35, 1.1);
        var passResult = matcher.evaluate("#FFA8A0", List.of(blueBg, red1, red2));
        assertThat(passResult.verified()).isTrue();
        assertThat(passResult.matchedIndex()).isIn(2, 3);

        // 합산이 1.5% < 2.0% -> 실패
        var tiny1 = new DominantColor("#D32F2F", 0xD3, 0x2F, 0x2F, 0.8);
        var tiny2 = new DominantColor("#E53935", 0xE5, 0x39, 0x35, 0.7);
        var failResult = matcher.evaluate("#FFA8A0", List.of(blueBg, tiny1, tiny2));
        assertThat(failResult.verified()).isFalse();
        assertThat(failResult.matchedIndex()).isNull();
        assertThat(failResult.similarityScore()).isLessThan(70.0);
    }

    @Test
    void foregroundColorPassesWhenOverallDominantColorsAreBackgroundOnly() {
        var greyBg = new DominantColor("#808080", 0x80, 0x80, 0x80, 60.0);
        var whiteBg = new DominantColor("#FFFFFF", 0xFF, 0xFF, 0xFF, 40.0);
        var pinkForeground = new DominantColor("#FF69B4", 0xFF, 0x69, 0xB4, 15.0);

        var analysis = new ColorAnalysisResult(List.of(greyBg, whiteBg), List.of(pinkForeground));
        var result = matcher.evaluate("#FFB4D5", analysis);

        assertThat(result.verified()).isTrue();
        assertThat(result.matchedFromForeground()).isTrue();
        assertThat(result.matchedHexCode()).isEqualTo("#FF69B4");
        assertThat(result.similarityScore()).isBetween(70.0, 100.0);
    }

    @Test
    void handlesNullEmptyAndUnknownTargetSafelyWithoutException() {
        var nullResult = matcher.evaluate("#FFA8A0", (ColorAnalysisResult) null);
        assertThat(nullResult.verified()).isFalse();
        assertThat(nullResult.matchedIndex()).isNull();
        assertThat(nullResult.similarityScore()).isEqualTo(0.0);

        var emptyResult = matcher.evaluate("#FFA8A0", ColorAnalysisResult.empty());
        assertThat(emptyResult.verified()).isFalse();
        assertThat(emptyResult.matchedIndex()).isNull();

        var unknownTarget = matcher.evaluate("#123456", List.of(new DominantColor("#123456", 0x12, 0x34, 0x56, 100.0)));
        assertThat(unknownTarget.verified()).isFalse();
    }

    private int[] hexToRgb(String hex) {
        int val = Integer.parseInt(hex.substring(1), 16);
        return new int[]{(val >> 16) & 0xFF, (val >> 8) & 0xFF, val & 0xFF};
    }
}
