package com.muldeum.backend.mission.controller;

import com.muldeum.backend.global.exception.BusinessException;
import com.muldeum.backend.global.exception.ErrorCode;
import com.muldeum.backend.global.response.ApiResponse;
import com.muldeum.backend.mission.dto.MissionVerifyResponse;
import com.muldeum.backend.mission.dto.TodayMissionResponse;
import com.muldeum.backend.mission.service.MissionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/missions")
@Tag(name = "미션 · 카메라 인증", description = "오늘의 색 미션 조회 및 카메라 사진 색상 인증 API")
public class MissionController {

    private final MissionService missionService;

    public MissionController(MissionService missionService) {
        this.missionService = missionService;
    }

    @Operation(summary = "홈·촬영 화면용 오늘의 색 조회 (B101·C101)", description = "오늘의 미션 색상과 인증 완료 여부, 내일의 예약 색상을 조회합니다. 오늘 배정된 미션이 없으면 기본 12색 중 하나를 자동 배정합니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "오늘의 색 조회 성공", content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                    {
                      "isSuccess": true,
                      "code": "COMMON200",
                      "message": "요청에 성공했습니다.",
                      "result": {
                        "missionId": 101,
                        "missionDate": "2026-12-18",
                        "colorId": 1,
                        "colorName": "빨강",
                        "hexCode": "#FFA8A0",
                        "isVerified": false,
                        "sourceType": "RANDOM",
                        "tomorrowColor": null
                      }
                    }
                    """))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "COMMON401 인증 필요"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "USER403 닉네임 미설정")
    })
    @GetMapping("/today")
    public ApiResponse<TodayMissionResponse> getTodayMission(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.onSuccess(missionService.getTodayMission(extractUserId(jwt)));
    }

    @Operation(summary = "카메라 사진 색상 인증 (C102~C104)", description = "JPEG/PNG 파일을 검증한 뒤 전체·전경(Foreground) 대표색(최대 10개)을 분석해 오늘의 색과 대조하고 상위 5개 대표색을 반환합니다. 인증 성공 시에만 S3에 저장하고 도감에 반영합니다. 파일당 최대 5MiB, 최대 2천만 픽셀 제한을 받습니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "색상 분석 완료 (isVerified 값으로 성공/실패 분기)", content = @Content(mediaType = "application/json", examples = {
                    @ExampleObject(name = "인증 성공", value = """
                            {
                              "isSuccess": true,
                              "code": "COMMON200",
                              "message": "요청에 성공했습니다.",
                              "result": {
                                "isVerified": true,
                                "targetColor": { "name": "빨강", "hexCode": "#FFA8A0" },
                                "representativeColors": ["#8C7A6B", "#D32F2F", "#F5EFE6", "#4A5568", "#D6C7B2"],
                                "matchedIndex": 2,
                                "similarityScore": 94.5,
                                "photoUrl": "https://gccloud-3rd-11-344381301770-us-east-1-an.s3.us-east-1.amazonaws.com/missions/1/101.jpg?X-Amz-Signature=...",
                                "userColorId": 1
                              }
                            }
                            """),
                    @ExampleObject(name = "인증 실패 (사진 미저장)", value = """
                            {
                              "isSuccess": true,
                              "code": "COMMON200",
                              "message": "요청에 성공했습니다.",
                              "result": {
                                "isVerified": false,
                                "targetColor": { "name": "빨강", "hexCode": "#FFA8A0" },
                                "representativeColors": ["#7D7D82", "#A8A8AD", "#D1D1D6", "#48484A", "#AEAEB2"],
                                "matchedIndex": null,
                                "similarityScore": 31.2,
                                "photoUrl": null,
                                "userColorId": null
                              }
                            }
                            """)
            })),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "COMMON400 빈 파일 또는 잘못된 이미지 형식"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "COMMON401 인증 필요"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "MISSION409 오늘 이미 색상 인증 완료"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "413", description = "COMMON413 5MB 용량 초과")
    })
    @PostMapping(value = "/today/verify", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<MissionVerifyResponse> verifyTodayMission(
            @AuthenticationPrincipal Jwt jwt,
            @Parameter(description = "실제 JPEG/PNG 파일 (최대 5MiB·2천만 픽셀). MIME과 실제 형식이 일치해야 함", required = true) @RequestPart("image") MultipartFile image,
            @Parameter(hidden = true) @RequestParam(name = "mockSuccess", required = false) String ignoredMockSuccess) {
        return ApiResponse.onSuccess(missionService.verifyTodayPhoto(extractUserId(jwt), image));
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
