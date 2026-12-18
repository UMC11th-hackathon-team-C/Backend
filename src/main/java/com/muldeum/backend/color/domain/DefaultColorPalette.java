package com.muldeum.backend.color.domain;

import java.util.Arrays;
import java.util.Optional;

// 도감 유리병 기본 12색(UI 파스텔 HEX)과 현실 사물 촬영 판정용 HSV 범위를 분리 정의
public enum DefaultColorPalette {

    RED("빨강", "#FFA8A0", false, 0.0, 18.0, 0.22, 0.20, 1.00, 0.0),
    ORANGE("주황", "#FFC48A", false, 29.0, 13.0, 0.22, 0.30, 1.00, 0.0),
    YELLOW("노랑", "#FFE680", false, 52.0, 14.0, 0.22, 0.35, 1.00, 0.0),
    YELLOW_GREEN("연두", "#CEDA9D", false, 84.0, 24.0, 0.15, 0.20, 1.00, 0.0),
    GREEN("초록", "#9FE3B4", false, 142.0, 36.0, 0.18, 0.20, 1.00, 0.0),
    SKY("하늘", "#9EDCF2", false, 194.0, 18.0, 0.18, 0.30, 1.00, 0.0),
    BLUE("파랑", "#A9B9FF", false, 229.0, 19.0, 0.20, 0.18, 1.00, 0.0),
    NAVY("남색", "#B8A1E3", false, 244.0, 29.0, 0.16, 0.15, 1.00, 0.0),
    PURPLE("보라", "#DCC2FA", false, 287.0, 25.0, 0.12, 0.20, 1.00, 0.0),
    PINK("분홍", "#FFB4D5", false, 335.0, 24.0, 0.12, 0.30, 1.00, 0.0),
    GRAY_DARK("회색 1", "#8E8E96", true, 0.0, 0.0, 0.22, 0.10, 0.68, 0.42),
    GRAY_LIGHT("회색 2", "#E4E4E7", true, 0.0, 0.0, 0.18, 0.65, 0.98, 0.85);

    private final String displayName;
    private final String hexCode;
    private final boolean achromatic;
    private final double hueCenter;
    private final double hueTolerance;
    // 유채색은 최소 채도(minSaturation), 무채색(회색 1·2)은 최대 허용 채도(maxSaturation)로 사용
    private final double saturationBound;
    private final double minValue;
    private final double maxValue;
    private final double targetValue;

    DefaultColorPalette(
            String displayName,
            String hexCode,
            boolean achromatic,
            double hueCenter,
            double hueTolerance,
            double saturationBound,
            double minValue,
            double maxValue,
            double targetValue) {
        this.displayName = displayName;
        this.hexCode = hexCode;
        this.achromatic = achromatic;
        this.hueCenter = hueCenter;
        this.hueTolerance = hueTolerance;
        this.saturationBound = saturationBound;
        this.minValue = minValue;
        this.maxValue = maxValue;
        this.targetValue = targetValue;
    }

    public static Optional<DefaultColorPalette> findByHexCode(String hexCode) {
        if (hexCode == null) {
            return Optional.empty();
        }
        return Arrays.stream(values())
                .filter(c -> c.hexCode.equalsIgnoreCase(hexCode.trim()))
                .findFirst();
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getHexCode() {
        return hexCode;
    }

    public boolean isAchromatic() {
        return achromatic;
    }

    public double getHueCenter() {
        return hueCenter;
    }

    public double getHueTolerance() {
        return hueTolerance;
    }

    public double getSaturationBound() {
        return saturationBound;
    }

    public double getMinValue() {
        return minValue;
    }

    public double getMaxValue() {
        return maxValue;
    }

    public double getTargetValue() {
        return targetValue;
    }
}
