package com.muldeum.backend.color.controller;

import com.muldeum.backend.color.dto.ColorDetailResponse;
import com.muldeum.backend.color.dto.ColorListResponse;
import com.muldeum.backend.color.dto.ColorMixRequest;
import com.muldeum.backend.color.dto.ColorMixResponse;
import com.muldeum.backend.color.dto.ColorSummary;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/colors")
@Tag(name = "컬러 도감 · 색 조합", description = "보유 색상 도감 조회 및 내일의 색 조합 API")
public class ColorController {

    private final ColorService colorService;

    public ColorController(ColorService colorService) {
        this.colorService = colorService;
    }

    @Operation(summary = "컬러 도감 목록 및 조합 게이지 조회 (E101·E104)", description = "모은 색 목록과 7일 인증당 1회 누적되는 조합 기회 게이지, 오늘 조합 가능 여부, 내일의 예약 색을 조회합니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "컬러 도감 조회 성공", content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                    {
                      "isSuccess": true,
                      "code": "COMMON200",
                      "message": "요청에 성공했습니다.",
                      "result": {
                        "collectedCount": 9,
                        "progressCount": 2,
                        "requiredCount": 7,
                        "remainingToNextMix": 5,
                        "availableMixCount": 1,
                        "canMixToday": true,
                        "tomorrowColor": null,
                        "colors": [
                          { "userColorId": 1, "colorId": 1, "name": "빨강", "hexCode": "#FFA8A0", "acquireType": "VERIFIED", "canUseForMix": true },
                          { "userColorId": 6, "colorId": 8, "name": "남색", "hexCode": "#B8A1E3", "acquireType": "MIXED", "canUseForMix": true }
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
                        "colorId": 8,
                        "colorName": "남색",
                        "hexCode": "#B8A1E3",
                        "acquireType": "MIXED",
                        "acquiredDate": "2026-12-15",
                        "verifyCount": 3,
                        "representativePhotoUrl": "https://gccloud-3rd-11-344381301770-us-east-1-an.s3.us-east-1.amazonaws.com/missions/1/99.jpg?X-Amz-Signature=...",
                        "parentColor1": { "colorId": 1, "name": "빨강", "hexCode": "#FFA8A0" },
                        "parentColor2": { "colorId": 7, "name": "파랑", "hexCode": "#A9B9FF" }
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

    @Operation(summary = "색 조합 결과 미리보기 (연출용)", description = "조합 연출 화면에서 탄생할 색상을 미리 조회합니다. 조합 기회를 차감하지 않습니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "조합 결과 미리보기 성공"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "COMMON400 동일 색상 또는 COLOR400 미보유 색상"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "COMMON401 인증 필요")
    })
    @GetMapping("/mix/preview")
    public ApiResponse<ColorSummary> previewMix(
            @AuthenticationPrincipal Jwt jwt,
            @Parameter(description = "첫 번째 재료 색상 ID", example = "1", required = true) @RequestParam("firstColorId") Long firstColorId,
            @Parameter(description = "두 번째 재료 색상 ID", example = "3", required = true) @RequestParam("secondColorId") Long secondColorId) {
        return ApiResponse.onSuccess(colorService.previewMix(extractUserId(jwt), firstColorId, secondColorId));
    }

    @Operation(summary = "색 조합 실행 및 내일의 색 예약 (E105~E107)", description = "보유한 서로 다른 두 색을 조합합니다. 조합 기회와 일 1회 제한은 항상 차감되며, saveToCollection이 true(기본값)이면 내일 미션으로만 예약합니다. false이면 예약하지 않습니다. 조합 응답의 userColorId는 항상 null이며, 예약일에 사진 인증에 성공해야 도감에 MIXED로 등록됩니다. 이미 보유한 색은 중복 등록하지 않습니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "색 조합 처리 성공", content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                    {
                      "isSuccess": true,
                      "code": "COMMON200",
                      "message": "요청에 성공했습니다.",
                      "result": {
                        "userColorId": null,
                        "newColor": { "colorId": 2, "name": "주황", "hexCode": "#FFC48A" },
                        "parentColor1": { "colorId": 1, "name": "빨강", "hexCode": "#FFA8A0" },
                        "parentColor2": { "colorId": 3, "name": "노랑", "hexCode": "#FFE680" },
                        "reservedDate": "2026-12-19",
                        "availableMixCount": 0,
                        "canMixToday": false
                      }
                    }
                    """))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "COMMON400 동일 색상, COLOR400 미보유 색상, COLOR401 조합 기회 부족"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "COMMON401 인증 필요"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "COLOR409 오늘 이미 조합 사용 완료")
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
