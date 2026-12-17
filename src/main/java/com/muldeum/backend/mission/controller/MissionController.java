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

    @Operation(summary = "촬영 화면용 오늘의 색 조회 (C101)", description = "카메라 촬영 진입 시 상단에 표시할 오늘의 미션 색상과 인증 완료 여부를 조회합니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "오늘의 색 조회 성공", content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                    {
                      "isSuccess": true,
                      "code": "COMMON200",
                      "message": "요청에 성공했습니다.",
                      "result": {
                        "missionId": 101,
                        "missionDate": "2026-12-17",
                        "colorId": 1,
                        "colorName": "빨강",
                        "hexCode": "#FFA8A0",
                        "isVerified": false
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

    @Operation(summary = "카메라 사진 색상 인증 Mock (C102~C104)", description = "JPEG/PNG 파일을 검증한 뒤 mockSuccess에 따라 고정된 판정 예시를 반환합니다. 실제 S3 저장·Rekognition 분석·DB 인증 처리는 아직 수행하지 않습니다. 파일당 최대 10MiB, 최대 2천만 픽셀이며 multipart 전체 요청도 10MiB 제한을 받습니다.")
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
                                "representativeColors": ["#8C7A6B", "#FFA8A0", "#F5EFE6", "#4A5568", "#D6C7B2"],
                                "matchedIndex": 2,
                                "similarityScore": 94.5,
                                "photoUrl": "https://muldeum-bucket.s3.ap-southeast-2.amazonaws.com/missions/1/today.jpg"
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
                                "photoUrl": null
                              }
                            }
                            """)
            })),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "COMMON400 빈 파일 또는 잘못된 이미지 형식"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "COMMON401 인증 필요"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "413", description = "COMMON413 10MB 용량 초과")
    })
    @PostMapping(value = "/today/verify", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<MissionVerifyResponse> verifyTodayMission(
            @AuthenticationPrincipal Jwt jwt,
            @Parameter(description = "실제 JPEG/PNG 파일 (최대 10MiB·2천만 픽셀). MIME과 실제 형식이 일치해야 함", required = true) @RequestPart("image") MultipartFile image,
            @Parameter(description = "Mock 테스트용 스위치 (true: 성공 응답, false: 실패 응답)") @RequestParam(name = "mockSuccess", defaultValue = "true") boolean mockSuccess) {
        return ApiResponse.onSuccess(missionService.verifyTodayPhoto(extractUserId(jwt), image, mockSuccess));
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
