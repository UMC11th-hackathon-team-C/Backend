package com.muldeum.backend.color.domain;

import com.muldeum.backend.color.entity.Color;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

// 피그마 공식 색상조합표(12공식) 1순위 매핑 + 비공식 쌍 평균 RGB 근접 도감색 폴백 계산기
@Component
public class ColorMixRecipe {

    private final Map<DefaultColorPalette, Map<DefaultColorPalette, DefaultColorPalette>> recipes =
            new EnumMap<>(DefaultColorPalette.class);

    public ColorMixRecipe() {
        // 피그마 색상조합표 12개 공식 (순서 무관)
        register(DefaultColorPalette.RED, DefaultColorPalette.YELLOW, DefaultColorPalette.ORANGE);
        register(DefaultColorPalette.YELLOW, DefaultColorPalette.BLUE, DefaultColorPalette.GREEN);
        register(DefaultColorPalette.YELLOW, DefaultColorPalette.SKY, DefaultColorPalette.GREEN);
        register(DefaultColorPalette.YELLOW, DefaultColorPalette.GREEN, DefaultColorPalette.YELLOW_GREEN);
        register(DefaultColorPalette.GREEN, DefaultColorPalette.BLUE, DefaultColorPalette.SKY);
        register(DefaultColorPalette.RED, DefaultColorPalette.BLUE, DefaultColorPalette.PURPLE);
        register(DefaultColorPalette.PINK, DefaultColorPalette.BLUE, DefaultColorPalette.PURPLE);
        register(DefaultColorPalette.RED, DefaultColorPalette.GRAY_LIGHT, DefaultColorPalette.PINK);
        register(DefaultColorPalette.RED, DefaultColorPalette.GREEN, DefaultColorPalette.GRAY_DARK);
        register(DefaultColorPalette.ORANGE, DefaultColorPalette.BLUE, DefaultColorPalette.GRAY_DARK);
        register(DefaultColorPalette.YELLOW, DefaultColorPalette.PURPLE, DefaultColorPalette.GRAY_DARK);
        register(DefaultColorPalette.SKY, DefaultColorPalette.PINK, DefaultColorPalette.GRAY_LIGHT);

        // 도감 '남색' 획득 경로 보강을 위한 인접 보조 공식
        register(DefaultColorPalette.BLUE, DefaultColorPalette.PURPLE, DefaultColorPalette.NAVY);
        register(DefaultColorPalette.BLUE, DefaultColorPalette.GRAY_DARK, DefaultColorPalette.NAVY);
    }

    private void register(DefaultColorPalette a, DefaultColorPalette b, DefaultColorPalette result) {
        recipes.computeIfAbsent(a, k -> new EnumMap<>(DefaultColorPalette.class)).put(b, result);
        recipes.computeIfAbsent(b, k -> new EnumMap<>(DefaultColorPalette.class)).put(a, result);
    }

    public Color resolveResultColor(
            Color first,
            Color second,
            List<Color> allPaletteColors,
            Set<Long> ownedColorIds) {
        DefaultColorPalette p1 = DefaultColorPalette.findByHexCode(first.getHexCode()).orElse(null);
        DefaultColorPalette p2 = DefaultColorPalette.findByHexCode(second.getHexCode()).orElse(null);

        // 1순위: 피그마 공식 색상조합표 일치
        if (p1 != null && p2 != null) {
            Map<DefaultColorPalette, DefaultColorPalette> sub = recipes.get(p1);
            if (sub != null && sub.containsKey(p2)) {
                DefaultColorPalette target = sub.get(p2);
                return allPaletteColors.stream()
                        .filter(c -> c.getHexCode().equalsIgnoreCase(target.getHexCode()))
                        .findFirst()
                        .orElseGet(() -> fallbackClosestColor(first, second, allPaletteColors, ownedColorIds));
            }
        }

        // 2순위: 공식표 외 조합 쌍은 두 재료의 평균 RGB와 가장 가까운 기본 12색(재료 2색 제외) 매핑
        return fallbackClosestColor(first, second, allPaletteColors, ownedColorIds);
    }

    private Color fallbackClosestColor(
            Color first,
            Color second,
            List<Color> allPaletteColors,
            Set<Long> ownedColorIds) {
        int[] rgb1 = hexToRgb(first.getHexCode());
        int[] rgb2 = hexToRgb(second.getHexCode());
        int avgR = (rgb1[0] + rgb2[0]) / 2;
        int avgG = (rgb1[1] + rgb2[1]) / 2;
        int avgB = (rgb1[2] + rgb2[2]) / 2;

        List<Color> candidates = allPaletteColors.stream()
                .filter(c -> !c.getId().equals(first.getId()) && !c.getId().equals(second.getId()))
                .toList();

        // 아직 미보유한 색이 있다면 미보유 색 중 가장 가까운 색을 우선 선택
        List<Color> unowned = candidates.stream()
                .filter(c -> !ownedColorIds.contains(c.getId()))
                .toList();
        List<Color> pool = unowned.isEmpty() ? candidates : unowned;

        return pool.stream()
                .min(Comparator.comparingDouble(c -> rgbDistanceSquared(avgR, avgG, avgB, hexToRgb(c.getHexCode()))))
                .orElse(first);
    }

    private double rgbDistanceSquared(int r1, int g1, int b1, int[] rgb2) {
        double dr = r1 - rgb2[0];
        double dg = g1 - rgb2[1];
        double db = b1 - rgb2[2];
        return dr * dr + dg * dg + db * db;
    }

    private int[] hexToRgb(String hexCode) {
        String clean = hexCode.startsWith("#") ? hexCode.substring(1) : hexCode;
        int value = Integer.parseInt(clean, 16);
        return new int[]{(value >> 16) & 0xFF, (value >> 8) & 0xFF, value & 0xFF};
    }
}
