
# 물듦 미션 · 컬렉션 · 컬러 도감 API 명세서

모든 엔드포인트는 로그인 후 발급받은 `Authorization: Bearer <accessToken>` 헤더가 필요하며, 닉네임 미설정 계정은 `403 USER403`을 반환합니다.

## 프론트엔드 필수 연동 규칙

1. **이미지 업로드 제한**: `POST /api/missions/today/verify`는 **5MB 이하의 JPEG 또는 PNG**만 허용합니다(최대 2천만 픽셀). 아이폰 촬영 원본(HEIC)은 반드시 JPEG로 변환·압축해 전송해 주세요. 투명 PNG는 서버에서 흰 배경에 합성한 불투명 PNG로 바꿔 AWS 분석·재검증·S3 저장에 동일하게 사용합니다. 변환 후에도 5MB 제한이 적용됩니다.
2. **S3 이미지 URL 유효시간**: `photoUrl`, `representativePhotoUrl`은 **60분간 유효한 S3 Presigned URL**입니다. 로컬 스토리지에 URL을 영구 캐싱하지 말고 API 응답의 최신 URL을 그대로 렌더링해 주세요.
3. **도감 기본 12색 기준** (UI·DB 파스텔 HEX 고정):
   - `빨강(#FFA8A0)`, `주황(#FFC48A)`, `노랑(#FFE680)`, `연두(#CEDA9D)`, `초록(#9FE3B4)`, `하늘(#9EDCF2)`, `파랑(#A9B9FF)`, `남색(#B8A1E3)`, `보라(#DCC2FA)`, `분홍(#FFB4D5)`, `먹색(#8E8E96)`, `회색(#E4E4E7)`
4. **기존 Mock 대비 하위 호환 변경점**:
   - 기존 URL과 응답 필드는 모두 유지되며, 아래 표의 신규 필드만 추가되었습니다.
   - `mockSuccess` 쿼리 파라미터는 제거되었으나 기존 코드 호환을 위해 보내더라도 무시하고 실제 색상 분석을 수행합니다.

---

## 엔드포인트 요약

|   메서드   | 경로                                   | 설명                                                        | 비고                                                                  |
| :--------: | -------------------------------------- | ----------------------------------------------------------- | --------------------------------------------------------------------- |
|  `GET`  | `/api/missions/today`                | 오늘의 색 미션 조회 (없으면 12색 중 자동 배정)              | `sourceType`, `tomorrowColor` 추가                                |
|  `POST`  | `/api/missions/today/verify`         | 카메라 사진 색상 인증 (`multipart/form-data`, `image`)  | 5MB 제한, 당일 재인증 `409 MISSION409`, `userColorId` 추가        |
|  `GET`  | `/api/collections/monthly`           | 월간 인증 달력 조회 (`?year=2026&month=12`)               | 인증 완료 날만 반환, `isVerified`, `sourceType` 추가              |
|  `GET`  | `/api/collections/{missionId}`       | 날짜별 인증 사진 팝업 상세 조회                             | 사진 삭제된 날은 `200 OK` + `photoUrl: null`, `hasPhoto: false` |
| `DELETE` | `/api/collections/{missionId}/photo` | 인증 사진 삭제 (달력 색상·도감 유지, 당일 재업로드 차단)   | 사진 없으면 `404 COLLECTION404`                                     |
|  `GET`  | `/api/colors`                        | 컬러 도감 목록 및 조합 게이지 조회                          | 7일 인증당 조합 기회 1회(누적, 일 1회 사용), `canUseForMix`, `tomorrowColor` 포함 |
|  `GET`  | `/api/colors/{userColorId}`          | 컬러 도감 색 상세 조회                                      | 획득 방법, 인증 횟수, 대표 사진, 조합 재료 2색                        |
|  `GET`  | `/api/colors/mix/preview`            | 색 조합 결과 미리보기 (`?firstColorId=1&secondColorId=7`) | 연출용, 조합 기회 차감 없음                                           |
|  `POST`  | `/api/colors/mix`                    | 색 조합 실행 및 내일의 색 예약                              | `saveToCollection` 기본 `true` (`false`면 기회만 차감)          |

---

## 주요 API 상세

### 1. 오늘의 색 조회 — `GET /api/missions/today`

```json
{
  "isSuccess": true,
  "code": "COMMON200",
  "message": "요청에 성공했습니다.",
  "result": {
    "missionId": 101,
    "missionDate": "2026-12-19",
    "colorId": 1,
    "colorName": "빨강",
    "hexCode": "#FFA8A0",
    "isVerified": false,
    "sourceType": "RANDOM",
    "tomorrowColor": null
  }
}
```

- 슬롯머신 첫 접속 연출 여부는 프론트 로컬 저장소에서 처리합니다.

### 2. 카메라 사진 색상 인증 — `POST /api/missions/today/verify`

- **Content-Type**: `multipart/form-data` / Part 이름: `image` (JPEG 또는 PNG, ≤ 5MB)
- **성공 응답 (`isVerified: true`)**:

```json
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
    "photoUrl": "https://...s3.us-east-1.amazonaws.com/...?X-Amz-Signature=...",
    "userColorId": 1
  }
}
```

- **실패 응답 (`isVerified: false`)**: S3에 저장하지 않으며 `matchedIndex: null`, `photoUrl: null`, `userColorId: null`을 반환합니다.

### 3. 컬렉션 사진 상세 — `GET /api/collections/{missionId}`

- **사진이 삭제된 날**에도 `200 OK`로 응답합니다(`photoUrl: null`, `hasPhoto: false`). 프론트 팝업에서 `"사진을 삭제한 날이에요"` UI를 표시하고, `userColorId`로 도감 상세 이동에 사용할 수 있습니다.

```json
{
  "isSuccess": true,
  "code": "COMMON200",
  "message": "요청에 성공했습니다.",
  "result": {
    "missionId": 99,
    "date": "2026-12-15",
    "dayOfWeek": "화",
    "colorName": "보라",
    "hexCode": "#DCC2FA",
    "photoUrl": null,
    "hasPhoto": false,
    "sourceType": "MIXED",
    "userColorId": 6
  }
}
```

### 4. 색 조합 실행 — `POST /api/colors/mix`

- **요청 Body**:

```json
{
  "firstColorId": 1,
  "secondColorId": 7,
  "saveToCollection": true
}
```

- `saveToCollection`은 생략 시 `true`로 동작합니다.
  - `true`: 조합 기회 차감 + 내일 미션 예약만 수행 (`userColorId: null`, `reservedDate` 반환). 도감에는 아직 등록하지 않습니다.
  - `false` ("저장하지 않을래요"): 무한 재시도 방지를 위해 조합 기회 및 당일 1회 제한만 차감 (`userColorId: null`, `reservedDate: null`)

- `saveToCollection`이라는 JSON 필드명은 기존 앱과의 호환을 위해 유지합니다. 화면 문구는 “내일 미션으로 예약”을 권장합니다.
- 조합 응답의 `userColorId`는 항상 `null`입니다. 조합 결과를 도감 목록에 바로 추가하지 말고, `tomorrowColor`로 예약 상태만 표시합니다.
- 예약일(KST)에 `POST /api/missions/today/verify`로 사진 인증에 성공하면 도감에 등록됩니다. 실패하거나 인증하지 않으면 등록되지 않습니다.
- 새로 획득하는 조합 색은 `acquireType=MIXED`, `verifyCount=1`이며 조합 재료 두 색을 유지합니다. 이미 보유한 색이면 항목을 추가하지 않고 인증 횟수·대표 사진만 갱신하며 최초 획득 방법은 유지합니다.
- 도감 목록·상세·프로필 색 개수·조합 재료에는 인증 횟수가 1 이상인 색만 포함하며, `GET /api/colors`의 각 항목은 `canUseForMix`(`verifyCount > 0`)를 함께 반환합니다. 이전 버전의 미인증 조합 항목(0회)은 삭제하지 않고 숨기며, 조합 재료로 요청 시 `400 COLOR400`을 반환합니다.
- 조합 기회(`availableMixCount`)와 게이지(`progressCount`, `remainingToNextMix`)는 도감 색 종류 수가 아니라 **누적 사진 인증 일수(`verified = true`, 조합 예약 미션 인증 포함)** 기준으로 7일당 1회 지급되며 미사용 시 누적됩니다. 사용은 하루 1회(`canMixToday`)로 제한되며, 인증 완료 색이 2개 이상일 때만 조합할 수 있습니다. 사진만 삭제한 인증 색과 인증 일수는 계속 유지됩니다.

### DB 반영

`daily_missions`에 nullable FK `parent_color1_id`, `parent_color2_id`를 추가하여 예약 시 재료를 보관합니다. MySQL 프로필의 `ddl-auto=update` 환경에서는 배포 시 추가됩니다. 스키마를 수동 관리한다면 배포 전에 두 컬럼과 `colors(id)` FK를 추가해야 합니다. 기존 예약의 재료 정보가 없으면 인증 후에도 부모 색은 null일 수 있습니다. 데이터 삭제나 조합 기회 환급은 수행하지 않습니다.

---

## 사진 삭제 실패 및 재시도

`DELETE /api/collections/{missionId}/photo`는 권한·사진 존재 확인 → S3 삭제 → DB 사진 경로 정리 순서로 처리합니다. 외부 S3 호출 중에는 DB 트랜잭션을 유지하지 않습니다.

- S3 삭제 실패: HTTP 503 / AWS503. 미션 사진 경로와 도감 대표 사진을 그대로 유지합니다. 프론트는 삭제 완료로 표시하지 말고 같은 missionId로 재시도할 수 있습니다.
- S3 삭제 성공 후 DB 처리 실패: 성공으로 응답하지 않으며 DB 롤백으로 경로가 남습니다. 같은 요청을 재시도하면 S3의 동일 객체 삭제 후 DB 정리를 다시 시도합니다. 이 사이에는 이전 사진 URL이 실제로 열리지 않을 수 있습니다.
- 모두 성공: HTTP 200 / deleted=true. 도감 색·인증 횟수·인증일 수는 유지하고 대표 사진은 남은 최신 인증 사진으로 대체합니다.
- DB 정리까지 완료된 후 동일 ID 재삭제: 기존 계약대로 HTTP 404 / COLLECTION404.

## 주요 에러 코드

|  HTTP  | `code`          | 발생 상황                                                                     |
| :-----: | ----------------- | ----------------------------------------------------------------------------- |
| `400` | `COMMON400`     | 잘못된 입력, 빈 파일, 지원하지 않는 이미지 형식(HEIC 등), 동일 색상 조합 요청 |
| `400` | `COLOR400`      | 도감에 보유하지 않거나 사진 인증이 완료되지 않은 색상을 조합 재료로 선택      |
| `400` | `COLOR401`      | 사용 가능한 조합 기회 부족 (7일 인증당 1회)                                   |
| `401` | `COMMON401`     | JWT 토큰 누락·만료·변조                                                     |
| `403` | `USER403`       | 닉네임 설정 미완료                                                            |
| `404` | `COMMON404`     | 존재하지 않거나 본인 소유가 아닌 미션·도감 항목                              |
| `404` | `COLLECTION404` | 이미 삭제되었거나 사진이 없는 미션에 사진 삭제 재요청                         |
| `405` | `COMMON405`     | 지원하지 않는 HTTP 메서드 요청                                                |
| `409` | `MISSION409`    | 오늘 이미 색상 인증 완료 (사진 삭제 후 당일 재업로드 포함)                    |
| `409` | `COLOR409`      | 오늘 이미 색 조합을 사용함 (일 1회 제한)                                      |
| `413` | `COMMON413`     | 업로드 파일 5MB 초과                                                          |
| `415` | `COMMON415`     | 지원하지 않는 Content-Type 요청 (멀티파트 누락 포함)                          |
| `503` | `AWS503`        | AWS Rekognition 또는 S3 연동 일시 오류                                        |

---

## DB 스키마 참고 (향후 확장용 예약 컬럼)

초기 ERD 기준으로 엔티티와 테이블에 포함되어 있으나, 해커톤 MVP 범위 조정 및 클라이언트 위임으로 현재 미사용 중인 컬럼입니다. 향후 2차 기능 확장 시 아래 용도로 사용합니다.

| 테이블 · 컬럼 | 현재 상태 (MVP) | 향후 확장 용도 |
| --- | --- | --- |
| `users.fcm_token` | 미사용 (푸시 알림 MVP 제외) | 매일 오늘의 색 배정·미인증 리마인드 푸시 발송 |
| `daily_missions.is_animation_seen` | 미사용 (프론트 로컬 저장소로 처리) | 재설치·다중 기기 접속 시 슬롯머신 1회 연출 서버 동기화 |
