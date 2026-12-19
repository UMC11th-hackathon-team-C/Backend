package com.muldeum.backend.mission.controller;

import com.muldeum.backend.global.exception.BusinessException;
import com.muldeum.backend.global.exception.ErrorCode;
import com.muldeum.backend.global.response.ApiResponse;
import com.muldeum.backend.mission.dto.CollectionDetailResponse;
import com.muldeum.backend.mission.dto.MonthlyCollectionResponse;
import com.muldeum.backend.mission.dto.PhotoDeleteResponse;
import com.muldeum.backend.mission.service.MissionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/collections")
@Tag(name = "컬렉션", description = "월간 인증 달력 및 날짜별 인증 사진 팝업 조회·삭제 API")
public class CollectionController {

    private final MissionService missionService;

    public CollectionController(MissionService missionService) {
        this.missionService = missionService;
    }

    @Operation(summary = "컬렉션 월간 달력 조회 (D101·D103)", description = "선택한 연·월의 인증 완료 기록과 사진 존재 여부를 날짜별로 조회합니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "월간 컬렉션 조회 성공", content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                    {
                      "isSuccess": true,
                      "code": "COMMON200",
                      "message": "요청에 성공했습니다.",
                      "result": {
                        "year": 2026,
                        "month": 12,
                        "days": [
                          {
                            "missionId": 95,
                            "date": "2026-12-11",
                            "colorName": "빨강",
                            "hexCode": "#FFA8A0",
                            "hasPhoto": true,
                            "isToday": false,
                            "isVerified": true,
                            "sourceType": "RANDOM"
                          },
                          {
                            "missionId": 99,
                            "date": "2026-12-15",
                            "colorName": "남색",
                            "hexCode": "#B8A1E3",
                            "hasPhoto": false,
                            "isToday": false,
                            "isVerified": true,
                            "sourceType": "MIXED"
                          }
                        ]
                      }
                    }
                    """))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "COMMON400 잘못된 연/월 파라미터"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "COMMON401 인증 필요")
    })
    @GetMapping("/monthly")
    public ApiResponse<MonthlyCollectionResponse> getMonthlyCollection(
            @AuthenticationPrincipal Jwt jwt,
            @Parameter(description = "조회 연도 (1~9999)", example = "2026", required = true) @RequestParam(name = "year") int year,
            @Parameter(description = "조회 월 (1~12)", example = "12", required = true) @RequestParam(name = "month") int month) {
        return ApiResponse.onSuccess(missionService.getMonthlyCollection(extractUserId(jwt), year, month));
    }

    @Operation(summary = "컬렉션 날짜별 인증 사진 팝업 조회 (D102)", description = "달력에서 인증한 날을 클릭했을 때 색상 정보와 그날 인증한 사진 URL(60분 유효 Presigned URL)을 조회합니다. 사진이 삭제된 날은 photoUrl이 null로 반환됩니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "인증 사진 상세 조회 성공", content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                    {
                      "isSuccess": true,
                      "code": "COMMON200",
                      "message": "요청에 성공했습니다.",
                      "result": {
                        "missionId": 99,
                        "date": "2026-12-15",
                        "dayOfWeek": "화",
                        "colorName": "남색",
                        "hexCode": "#B8A1E3",
                        "photoUrl": "https://gccloud-3rd-11-344381301770-us-east-1-an.s3.us-east-1.amazonaws.com/missions/1/99.jpg?X-Amz-Signature=...",
                        "hasPhoto": true,
                        "sourceType": "MIXED",
                        "userColorId": 6
                      }
                    }
                    """))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "COMMON401 인증 필요"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "COMMON404 해당 인증 기록 없음")
    })
    @GetMapping("/{missionId}")
    public ApiResponse<CollectionDetailResponse> getCollectionDetail(
            @AuthenticationPrincipal Jwt jwt,
            @Parameter(description = "조회할 일별 미션 ID", example = "99", required = true) @PathVariable("missionId") Long missionId) {
        return ApiResponse.onSuccess(missionService.getCollectionDetail(extractUserId(jwt), missionId));
    }

    @Operation(summary = "컬렉션 인증 사진 삭제 (D102)", description = "S3 삭제 성공 후 DB의 사진 경로를 정리합니다. S3 실패 시 503으로 응답하며 경로를 유지해 같은 미션 ID로 재시도할 수 있습니다. 인증 완료 상태와 도감 기록은 유지되고 당일 재업로드는 차단됩니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "인증 사진 삭제 성공", content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                    {
                      "isSuccess": true,
                      "code": "COMMON200",
                      "message": "요청에 성공했습니다.",
                      "result": {
                        "missionId": 99,
                        "deleted": true
                      }
                    }
                    """))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "COMMON401 인증 필요"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "COLLECTION404 삭제할 사진 없음 또는 COMMON404 기록 없음"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", description = "AWS503 S3 삭제 실패. 사진 경로를 유지하므로 같은 ID로 재시도 가능")
    })
    @DeleteMapping("/{missionId}/photo")
    public ApiResponse<PhotoDeleteResponse> deleteCollectionPhoto(
            @AuthenticationPrincipal Jwt jwt,
            @Parameter(description = "사진을 삭제할 일별 미션 ID", example = "99", required = true) @PathVariable("missionId") Long missionId) {
        return ApiResponse.onSuccess(missionService.deleteCollectionPhoto(extractUserId(jwt), missionId));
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
