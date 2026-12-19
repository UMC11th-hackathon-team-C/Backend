package com.muldeum.backend.color.domain;

import com.muldeum.backend.color.entity.Color;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ColorMixRecipeTest {

    private final ColorMixRecipe recipe = new ColorMixRecipe();
    private List<Color> palette;

    @BeforeEach
    void setUp() throws Exception {
        palette = new ArrayList<>();
        long id = 1L;
        for (DefaultColorPalette p : DefaultColorPalette.values()) {
            Color c = new Color(p.getHexCode(), p.getDisplayName(), true);
            Field idField = Color.class.getDeclaredField("id");
            idField.setAccessible(true);
            idField.set(c, id++);
            palette.add(c);
        }
    }

    @Test
    void figmaOfficialRecipesMatchRegardlessOfOrder() {
        assertMix("빨강", "노랑", "주황");
        assertMix("노랑", "빨강", "주황");
        assertMix("노랑", "파랑", "초록");
        assertMix("노랑", "하늘", "초록");
        assertMix("노랑", "초록", "연두");
        assertMix("초록", "파랑", "하늘");
        assertMix("빨강", "파랑", "보라");
        assertMix("분홍", "파랑", "보라");
        assertMix("빨강", "회색 2", "분홍");
        assertMix("빨강", "초록", "회색 1");
        assertMix("주황", "파랑", "회색 1");
        assertMix("노랑", "보라", "회색 1");
        assertMix("하늘", "분홍", "회색 2");
    }

    @Test
    void nonOfficialPairFallsBackToUnownedPaletteColorExcludingParents() {
        Color orange = findByName("주황");
        Color yellow = findByName("노랑");

        Color result = recipe.resolveResultColor(orange, yellow, palette, Set.of(orange.getId(), yellow.getId()));
        assertThat(result.getId()).isNotEqualTo(orange.getId());
        assertThat(result.getId()).isNotEqualTo(yellow.getId());
    }

    private void assertMix(String firstName, String secondName, String expectedName) {
        Color first = findByName(firstName);
        Color second = findByName(secondName);
        Color result = recipe.resolveResultColor(first, second, palette, Set.of(first.getId(), second.getId()));
        assertThat(result.getName()).isEqualTo(expectedName);
    }

    private Color findByName(String name) {
        return palette.stream()
                .filter(c -> c.getName().equals(name))
                .findFirst()
                .orElseThrow();
    }
}
