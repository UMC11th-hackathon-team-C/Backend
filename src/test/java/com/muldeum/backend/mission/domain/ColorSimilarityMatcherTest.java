package com.muldeum.backend.mission.domain;

import com.muldeum.backend.color.domain.DefaultColorPalette;
import com.muldeum.backend.mission.infra.DominantColor;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ColorSimilarityMatcherTest {

    private final ColorSimilarityMatcher matcher = new ColorSimilarityMatcher(5.0);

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

        // 차콜 회색(#3A3A40) -> 회색 1(#8E8E96) 통과, 밝은 종이(#ECECEF) -> 회색 2(#E4E4E7) 통과
        var charcoal = new DominantColor("#3A3A40", 0x3A, 0x3A, 0x40, 40.0);
        var paper = new DominantColor("#ECECEF", 0xEC, 0xEC, 0xEF, 40.0);
        assertThat(matcher.evaluate("#8E8E96", List.of(charcoal)).verified()).isTrue();
        assertThat(matcher.evaluate("#8E8E96", List.of(paper)).verified()).isFalse();
        assertThat(matcher.evaluate("#E4E4E7", List.of(paper)).verified()).isTrue();
        assertThat(matcher.evaluate("#E4E4E7", List.of(charcoal)).verified()).isFalse();
    }

    @Test
    void rejectsSmallNoiseBelowPixelThreshold() {
        var tinyRed = new DominantColor("#D32F2F", 0xD3, 0x2F, 0x2F, 3.0);
        var blueBg = new DominantColor("#1E3A8A", 0x1E, 0x3A, 0x8A, 90.0);

        var result = matcher.evaluate("#FFA8A0", List.of(blueBg, tinyRed));
        assertThat(result.verified()).isFalse();
        assertThat(result.matchedIndex()).isNull();
        assertThat(result.similarityScore()).isLessThan(70.0);
    }

    private int[] hexToRgb(String hex) {
        int val = Integer.parseInt(hex.substring(1), 16);
        return new int[]{(val >> 16) & 0xFF, (val >> 8) & 0xFF, val & 0xFF};
    }
}
