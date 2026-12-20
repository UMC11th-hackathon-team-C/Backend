package com.muldeum.backend.color.domain;

import com.muldeum.backend.color.entity.Color;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

// 피그마 공식 색상조합표(12공식) 1순위 매핑 + 비공식 쌍 남색 고정 폴백 계산기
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
                        .orElseGet(() -> findNavy(allPaletteColors, first));
            }
        }

        // 2순위: 공식표 외 조합 쌍은 모두 남색으로 고정
        return findNavy(allPaletteColors, first);
    }

    // 기본 팔레트에서 남색을 찾고, 없으면 첫 번째 재료색을 반환
    private Color findNavy(List<Color> allPaletteColors, Color defaultColor) {
        return allPaletteColors.stream()
                .filter(c -> c.getHexCode().equalsIgnoreCase(DefaultColorPalette.NAVY.getHexCode()))
                .findFirst()
                .orElse(defaultColor);
    }
}
