# 카카오 로그인 · 닉네임 · 내 정보

## 프론트 연결 순서

1. 카카오 Flutter SDK에서 로그인하여 **카카오 액세스 토큰**을 받습니다. 사용자가 취소하면 로그인 화면에 머물고 백엔드는 호출하지 않습니다.
2. `POST /api/auth/kakao`에 전달합니다. 서버는 카카오 토큰 정보와 사용자 조회 API를 호출하여 앱 ID, 만료, 사용자 ID를 확인합니다. 카카오 ID가 없으면 자동 가입합니다.
3. 응답의 **물듦 accessToken과 refreshToken**을 안전한 저장소에 함께 보관합니다. 일반 API 요청은 `Authorization: Bearer {물듦 accessToken}` 헤더를 사용합니다. 카카오 토큰·리프레시 토큰을 이 헤더에 넣지 않습니다.
4. `needsNickname=true`이면 닉네임 설정, `false`이면 홈으로 이동합니다. 닉네임 미설정 회원도 내 정보·최초 닉네임 설정·회원탈퇴와 토큰 갱신·로그아웃을 사용할 수 있으며, 다른 서비스 API는 설정 후 사용합니다.
5. 앱 재실행 시 저장된 물듦 액세스 토큰으로 `GET /api/users/me`를 호출합니다. 200이면 위 분기를 따릅니다. 401이면 저장된 refreshToken으로 `POST /api/auth/refresh`를 호출하고, 성공하면 응답의 두 토큰을 함께 교체한 뒤 내 정보를 한 번 재조회합니다. 갱신이 `REFRESH401`이거나 refreshToken이 없으면 두 토큰을 지우고 로그인 화면으로 이동합니다. 네트워크 오류·5xx에서는 토큰을 곧바로 삭제하지 않고 재시도를 안내합니다. refresh 요청에는 Authorization 헤더를 넣지 않습니다.

물듦 액세스 토큰은 기본 3,600초이며, 로그인 응답에 refreshToken과 refreshExpiresIn(기본 14일)이 추가됩니다. 계정당 최신 갱신 세션 1개를 유지하고 POST /api/auth/refresh 및 /api/auth/logout을 제공합니다. [로그인 유지·프론트 변경사항](refresh-token-api.md)과 [회원탈퇴](withdrawal-api.md)를 함께 참고하세요.

## 요청 및 응답

모든 요청 본문은 `Content-Type: application/json`입니다. Path/Query 파라미터는 없습니다. Swagger UI의 Authorize에는 물듦 JWT 값만 입력합니다.

| API | 인증 | 본문 | 결과 |
| --- | --- | --- | --- |
| POST /api/auth/kakao | 불필요 | kakaoAccessToken: 필수 문자열, 1~4096자, 공백만 불가 | accessToken, tokenType, expiresIn(초), needsNickname, refreshToken, refreshExpiresIn(초) |
| GET /api/users/me | 물듦 Bearer JWT | 없음 | userId, nickname, verifiedDayCount, colorCount, needsNickname |
| PATCH /api/users/me/nickname | 물듦 Bearer JWT | nickname: 필수 문자열, 2~10자, 앞뒤 공백 불가 | 내 정보와 동일 |

로그인 요청:

```json
{"kakaoAccessToken":"카카오 SDK에서 받은 토큰"}
```

첫 가입 성공(HTTP 200):

```json
{"isSuccess":true,"code":"COMMON200","message":"요청에 성공했습니다.","result":{"accessToken":"물듦 JWT","tokenType":"Bearer","expiresIn":3600,"needsNickname":true,"refreshToken":"1.example-refresh-token","refreshExpiresIn":1209600}}
```

닉네임 설정 요청:

```json
{"nickname":"진저"}
```

내 정보 및 닉네임 설정 성공(HTTP 200):

```json
{"isSuccess":true,"code":"COMMON200","message":"요청에 성공했습니다.","result":{"userId":1,"nickname":"진저","verifiedDayCount":0,"colorCount":0,"needsNickname":false}}
```

최초 조회 시 nickname은 null입니다. 인증일 수는 인증 완료된 daily_missions 행 개수, 색상 수는 user_colors 행 개수입니다. 기존 회원도 닉네임이 비어 있으면 설정 화면으로 이동합니다. 닉네임 설정은 최초 1회이며 동일 값 재전송은 성공합니다. 중복 확인은 설정 API의 409 응답으로 처리합니다.

## 오류

| HTTP | code | 조건 |
| --- | --- | --- |
| 400 | COMMON400 | 필수 값 누락, 길이/공백 조건 위반, 잘못된 JSON |
| 401 | AUTH401 | 카카오 토큰 무효·만료·다른 앱·사용자 ID 불일치 |
| 401 | COMMON401 | 물듦 JWT 없음·만료·변조, 존재하지 않는 회원 |
| 403 | USER403 | 닉네임 설정 전 다른 서비스 API 접근 |
| 409 | USER409 | 이미 사용 중인 닉네임 |
| 409 | USER410 | 이미 설정한 닉네임을 다른 값으로 변경 시도 |
| 503 | AUTH503 | 카카오 연결 실패·상위 서버 오류·앱 ID 미설정 |

닉네임 중복 확인 버튼은 공개 `GET /api/users/check-nickname?nickname=진저`를 사용합니다. 설정 시에도 중복을 다시 검사합니다.

중복 닉네임 예시(HTTP 409):

```json
{"isSuccess":false,"code":"USER409","message":"이미 사용 중이에요","result":null}
```

## 실행 및 배포 설정

| 환경변수 | 용도 |
| --- | --- |
| KAKAO_APP_ID | Kakao Developers의 숫자 앱 ID. Native/REST API 키와 다름 |
| JWT_SECRET | 32바이트 이상의 무작위 비밀키. 미설정이면 서버 시작 실패 |
| JWT_TTL_SECONDS | 선택, 기본 3600. 허용 범위 60~86400초 |
| SPRING_PROFILES_ACTIVE | EC2/RDS는 mysql, 로컬 기본 local(H2) |
| DB_URL / DB_USERNAME / DB_PASSWORD | 기존 RDS 접속 설정 유지 |

**main에 배포하기 전에** EC2의 기존 systemd 환경변수 파일(`/etc/muldeum.env`)에 KAKAO_APP_ID와 JWT_SECRET을 추가합니다. 키는 `openssl rand -hex 32`로 생성하고 서버에만 보관하세요. 파일 내용과 토큰을 저장소·PR·로그에 올리지 않습니다. 단순 환경변수 파일 수정은 `sudo systemctl restart muldeum`으로 반영합니다.

ERD 완성본의 users.kakao_id UNIQUE, nickname nullable을 유지합니다. 기능명세의 닉네임 중복 금지를 위해 nickname에도 UNIQUE를 추가했습니다. 기존 데이터가 있다면 배포 전에 다음 조회 결과가 없는지 확인하세요. 중복이 있으면 정리한 뒤 제약을 적용해야 합니다. Hibernate DDL 로그에서 UNIQUE 적용 여부도 확인합니다.

```sql
SELECT nickname, COUNT(*)
FROM users
WHERE nickname IS NOT NULL
GROUP BY nickname
HAVING COUNT(*) > 1;
```

## 검증 범위 및 문서 상태

로컬 가짜 카카오 HTTP 서버와 실제 Spring Security·JWT·H2 DB를 연결한 통합 테스트를 제공합니다. 잘못된 앱/만료/변조, 자동 가입, 동시 가입, 닉네임 중복, 자동 로그인, health/OpenAPI를 검증합니다. 실제 카카오 앱·모바일 SDK·RDS에서의 연동은 별도 확인이 필요합니다. 로컬 H2 데이터는 서버 종료 시 사라집니다.

`/health`, `/swagger-ui.html`, `/swagger-ui/**`, `/v3/api-docs/**`는 인증 없이 열립니다. 신규 기능 API는 기본적으로 물듦 JWT와 닉네임 설정이 필요하므로 담당자와 테스트 시 이를 맞춰 주세요.

기능명세(A103~A105), 기존 엔티티, 제공된 ERD 완성본을 기준으로 구현했습니다. Figma 화면은 직접 확인하지 못했습니다. 노션 페이지 작성은 사용자 요청에 따라 최종 단계에서 진행합니다.


토큰 응답의 기존 예시에 더해 `result.refreshToken`(String)과 `result.refreshExpiresIn`(Number, 초)을 함께 저장합니다. 카카오 SDK 토큰이 아닌 물듦 리프레시 토큰으로 갱신합니다. 상세 요청·응답·오류는 [갱신 API](refresh-token-api.md)를 기준으로 확인하세요.
