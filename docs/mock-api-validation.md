# 카메라·컬렉션·도감 Mock API 검증

PR #16은 프론트 연결을 위한 고정 응답 단계입니다. 실제 S3 저장·삭제, Rekognition 분석, 미션·도감 DB 변경은 아직 수행하지 않습니다. `mockSuccess`는 분석 결과가 아닌 테스트 분기입니다.

## 입력 오류 규격

| 입력 | HTTP | code | 메시지 |
| --- | --- | --- | --- |
| 필수 year/month 누락·숫자 변환 실패·잘못된 ID 형식 | 400 | COMMON400 | 필수 파라미터·파일 또는 입력 형식을 확인해 주세요. |
| multipart의 image 파트 누락·잘못된 mockSuccess | 400 | COMMON400 | 필수 파라미터·파일 또는 입력 형식을 확인해 주세요. |
| year 1~9999 / month 1~12 범위 위반 | 400 | COMMON400 | 잘못된 요청 값입니다. |
| 빈 파일·이미지가 아닌 파일·잘못된 MIME·손상된 이미지 | 400 | COMMON400 | 잘못된 요청 값입니다. |
| 파일당 10MiB 또는 multipart 요청 전체 10MiB 초과 | 413 | COMMON413 | 업로드 허용 용량을 초과했습니다. |

실패 본문:

```json
{
  "isSuccess": false,
  "code": "COMMON400",
  "message": "필수 파라미터·파일 또는 입력 형식을 확인해 주세요.",
  "result": null
}
```

사진은 실제 디코딩 가능한 JPEG 또는 PNG여야 하며 MIME(`image/jpeg`, `image/png`)과 일치해야 합니다. 과도한 메모리 사용을 막기 위해 디코딩 전 최대 2천만 픽셀을 검사하고, 초과 시 400입니다. 프론트는 HEIC 등을 JPEG/PNG로 변환하고 파일 크기·해상도를 조절해서 전송해야 합니다. multipart 헤더도 요청 크기에 포함되므로 파일은 10MiB보다 작게 보내세요.

## 정상·실패 분기

- 유효 JPEG/PNG + mockSuccess=true(기본): HTTP 200, result.isVerified=true.
- 유효 JPEG/PNG + mockSuccess=false: HTTP 200, result.isVerified=false, photoUrl=null.
- 고정 예시 URL은 실제 사진이 업로드되었음을 의미하지 않습니다.
- 인증 대상 경로는 물듦 JWT가 필요합니다. 토큰 없음은 401, 닉네임 미설정은 403입니다.
- 누락 또는 변환 실패 입력은 공통 처리기를 통해 400으로 반환하므로 자체 인증과 함께 병합해도 같은 오류 봉투를 사용합니다.

실제 AWS·DB 연결 전 Mock API 회귀 테스트와 기존 카카오/자체 인증 테스트를 함께 실행해 호환성을 확인합니다. 실제 연동 완료 여부와 별개로 기록해야 합니다.
