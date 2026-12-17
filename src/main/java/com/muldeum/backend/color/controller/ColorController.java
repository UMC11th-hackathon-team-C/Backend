package com.muldeum.backend.color.controller;

import com.muldeum.backend.color.dto.ColorDetailResponse;
import com.muldeum.backend.color.dto.ColorListResponse;
import com.muldeum.backend.color.dto.ColorMixRequest;
import com.muldeum.backend.color.dto.ColorMixResponse;
import com.muldeum.backend.color.service.ColorService;
import com.muldeum.backend.global.exception.BusinessException;
import com.muldeum.backend.global.exception.ErrorCode;
import com.muldeum.backend.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/colors")
@Tag(name = "컬러 도감 · 색 조합", description = "보유 색상 도감 조회 및 내일의 색 조합 API")
public class ColorController {

    private final ColorService colorService;

    public ColorController(ColorService colorService) {
        this.colorService = colorService;
    }

    @Operation(summary = "컬러 도감 목록 및 조합 게이지 조회 (E101·E104)", description = "모은 색 목록과 7개당 1회 주어지는 조합 기회 게이지, 오늘 조합 가능 여부, 내일의 예약 색을 조회합니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "컬러 도감 조회 성공", content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                    {
                      "isSuccess": true,
                      "code": "COMMON200",
                      "message": "요청에 성공했습니다.",
                      "result": {
                        "collectedCount": 12,
                        "progressCount": 5,
                        "requiredCount": 7,
                        "remainingToNextMix": 2,
                        "availableMixCount": 1,
                        "canMixToday": true,
                        "tomorrowColor": null,
                        "colors": [
                          { "userColorId": 1, "colorId": 1, "name": "레드", "hexCode": "#FFA8A0", "acquireType": "VERIFIED" },
                          { "userColorId": 6, "colorId": 7, "name": "라벤더 퍼플", "hexCode": "#B8A1E3", "acquireType": "MIXED" }
                        ]
                      }
                    }
                    """))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "COMMON401 인증 필요")
    })
    @GetMapping
    public ApiResponse<ColorListResponse> getMyColors(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.onSuccess(colorService.getMyColors(extractUserId(jwt)));
    }

    @Operation(summary = "컬러 도감 색 상세 조회 (E102·E103)", description = "특정 보유 색의 획득 방법(인증/조합), 첫 획득 날짜, 누적 인증 횟수, 조합 재료 두 색을 조회합니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "색 상세 조회 성공", content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                    {
                      "isSuccess": true,
                      "code": "COMMON200",
                      "message": "요청에 성공했습니다.",
                      "result": {
                        "userColorId": 6,
                        "colorId": 7,
                        "colorName": "라벤더 퍼플",
                        "hexCode": "#B8A1E3",
                        "acquireType": "MIXED",
                        "acquiredDate": "2026-12-15",
                        "verifyCount": 3,
                        "representativePhotoUrl": "https://muldeum-bucket.s3.ap-southeast-2.amazonaws.com/missions/1/99.jpg",
                        "parentColor1": { "colorId": 1, "name": "레드", "hexCode": "#FFA8A0" },
                        "parentColor2": { "colorId": 6, "name": "블루", "hexCode": "#A9B9FF" }
                      }
                    }
                    """))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "COMMON401 인증 필요"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "COMMON404 도감에 해당 색상 없음")
    })
    @GetMapping("/{userColorId}")
    public ApiResponse<ColorDetailResponse> getColorDetail(
            @AuthenticationPrincipal Jwt jwt,
            @Parameter(description = "조회할 도감 항목 ID (user_colors PK)", example = "6", required = true) @PathVariable("userColorId") Long userColorId) {
        return ApiResponse.onSuccess(colorService.getColorDetail(extractUserId(jwt), userColorId));
    }

    @Operation(summary = "색 조합 실행 및 내일의 색 예약 (E105~E107)", description = "보유한 서로 다른 두 색을 조합해 새 색상을 도감에 '조합(MIXED)'으로 등록하고 내일의 색으로 즉시 예약합니다. 하루에 한 번만 사용할 수 있습니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "색 조합 및 내일의 색 예약 성공", content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                    {
                      "isSuccess": true,
                      "code": "COMMON200",
                      "message": "요청에 성공했습니다.",
                      "result": {
                        "userColorId": 13,
                        "newColor": { "colorId": 4, "name": "민트", "hexCode": "#9FE3B4" },
                        "parentColor1": { "colorId": 1, "name": "레드", "hexCode": "#FFA8A0" },
                        "parentColor2": { "colorId": 5, "name": "하늘", "hexCode": "#9EDCF2" },
                        "reservedDate": "2026-12-18",
                        "availableMixCount": 0,
                        "canMixToday": false
                      }
                    }
                    """))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "COMMON400 동일 색상 선택·기회 부족·일일 제한 초과"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "COMMON401 인증 필요")
    })
    @PostMapping("/mix")
    public ApiResponse<ColorMixResponse> mixColors(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ColorMixRequest request) {
        return ApiResponse.onSuccess(colorService.mixColors(extractUserId(jwt), request));
    }

    private Long extractUserId(Jwt jwt) {
        if (jwt == null || jwt.getSubject() == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        try {
            return Long.valueOf(jwt.getSubject());
        } catch (NumberFormatException e) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
    }
}