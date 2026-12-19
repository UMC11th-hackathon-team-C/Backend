# 로그인 유지 · 리프레시 토큰 API / 프론트 전달사항

## 변경 요약

자체 가입·자체 로그인·카카오 로그인 응답에 `refreshToken`, `refreshExpiresIn`이 추가됩니다. 기존 `accessToken`, `tokenType`, `expiresIn`, `needsNickname`은 유지합니다. 새 로그인 이후부터 두 토큰을 안전한 저장소에 함께 저장하세요. 기존 앱에 액세스 토큰만 남아 있다면 이번 기능 사용을 위해 한 번 다시 로그인해야 합니다.

- 액세스 토큰: 기존 HS256 JWT, 기본 3,600초
- 리프레시 토큰: 예측 불가능한 난수 기반 토큰, 기본 1,209,600초(14일)
- 갱신마다 새 토큰 쌍으로 교체하며, 리프레시 유효기간은 새 발급 시점부터 다시 계산
- 계정당 최신 갱신 세션 1개. 다른 기기·새 로그인은 이전 refreshToken을 무효화
- DB에는 리프레시 토큰의 SHA-256 해시와 만료 시각만 저장. 토큰 원문은 로그·문서·Git에 기록하지 않음

## 로그인·가입·갱신 성공 응답

가입 HTTP 201, 로그인·갱신 HTTP 200. 본문 성공 코드는 COMMON200입니다. 아래 값은 가상 예시입니다.

```json
{
  "isSuccess": true,
  "code": "COMMON200",
  "message": "요청에 성공했습니다.",
  "result": {
    "accessToken": "example-service-jwt",
    "tokenType": "Bearer",
    "expiresIn": 3600,
    "needsNickname": false,
    "refreshToken": "1.example-refresh-token",
    "refreshExpiresIn": 1209600
  }
}
```

| 필드 | 자료형 | 설명 |
| --- | --- | --- |
| accessToken | String | 일반 API Authorization 헤더용 |
| tokenType | String | Bearer |
| expiresIn | Number | 액세스 토큰 유효기간(초) |
| needsNickname | Boolean | true이면 최초 닉네임 설정으로 이동 |
| refreshToken | String | 갱신·로그아웃 본문에만 사용 |
| refreshExpiresIn | Number | 리프레시 토큰 유효기간(초) |

## POST /api/auth/refresh

Path / Query: 없음. Authorization: **넣지 않음**. 만료된 액세스 토큰을 헤더에 넣으면 인증 필터에서 먼저 거절될 수 있습니다. 물듦 refreshToken을 본문으로 전달하며 카카오 SDK 토큰은 사용하지 않습니다.

| Body 필드 | 자료형 | 필수 | 조건 |
| --- | --- | --- | --- |
| refreshToken | String | O | 비어 있지 않은 최신 토큰, 최대 256자 |

```json
{ "refreshToken": "1.example-refresh-token" }
```

성공 응답은 위 토큰 쌍 형식입니다. 이전 refreshToken은 즉시 사용할 수 없으므로 **응답의 두 토큰을 함께 교체 저장**합니다.

| HTTP | code | 의미 |
| --- | --- | --- |
| 200 | COMMON200 | 토큰 쌍 교체 성공 |
| 400 | COMMON400 | 빈 값·누락·길이 초과·잘못된 JSON |
| 401 | REFRESH401 | 만료·잘못된 토큰·이미 교체된 토큰·다른 로그인·탈퇴 계정 |

```json
{
  "isSuccess": false,
  "code": "REFRESH401",
  "message": "로그인 유지 기간이 만료됐거나 유효하지 않습니다. 다시 로그인해 주세요.",
  "result": null
}
```

## POST /api/auth/logout

Path / Query: 없음. Authorization: 넣지 않음. Body는 갱신과 같은 `refreshToken` 필드입니다.

현재 저장된 리프레시 토큰과 일치할 때만 폐기합니다. 이미 폐기·교체된 토큰으로 재요청해도 200이며 최신 다른 세션을 끊지 않습니다. 본문 형식 오류는 400 COMMON400입니다.

```json
{
  "isSuccess": true,
  "code": "COMMON200",
  "message": "요청에 성공했습니다.",
  "result": { "loggedOut": true }
}
```

로그아웃은 리프레시 세션을 폐기합니다. 이미 발급된 액세스 JWT 자체를 즉시 블랙리스트 처리하지 않으므로 유효기간까지 사용할 수 있습니다. 프론트는 서버 응답과 무관하게 로그아웃 동작에서 로컬의 두 토큰·사용자 캐시를 지워야 합니다. 네트워크 실패 시 서버의 갱신 세션까지 폐기됐다고 보장할 수 없습니다. 카카오 앱 연결은 유지합니다. 연결 해제·데이터 삭제는 회원탈퇴 API입니다.

## 구민 전달: 프론트 변경 순서

1. 가입·자체/카카오 로그인 성공 시 accessToken과 refreshToken을 함께 저장합니다.
2. 일반 API에는 accessToken만 Bearer 헤더로 전송합니다.
3. 일반 인증 API에서 401이면 기존 토큰을 바로 지우기 전에 refreshToken으로 갱신합니다. 로그인 실패 LOCAL401·카카오 인증 실패 등에 갱신 인터셉터를 적용하지 않습니다.
4. 같은 시점의 401 요청은 갱신 Promise/Future 하나를 공유합니다. 나머지는 기다린 뒤 새 액세스 토큰을 사용합니다.
5. 갱신 성공 시 두 토큰을 먼저 함께 저장하고 원래 요청을 한 번만 재시도합니다. 무한 재시도하지 않습니다.
6. 갱신이 REFRESH401이면 두 토큰을 삭제하고 로그인으로 이동합니다. 네트워크·5xx 오류는 재시도 안내하고 토큰을 무조건 삭제하지 않습니다.
7. refresh/logout 요청은 Bearer 헤더·일반 401 갱신 인터셉터를 적용하지 않는 별도 호출 경로를 사용합니다.
8. 앱 재실행 시 내 정보 조회 → 필요 시 갱신 → 새 액세스 토큰으로 내 정보 재조회. needsNickname=true이면 닉네임 설정으로 이동합니다.
9. 로그아웃 시 최신 refreshToken으로 서버 로그아웃을 시도하고 로컬 두 토큰을 정리합니다. 탈퇴 시작 시 서버도 갱신 세션을 폐기합니다.

리프레시 토큰 교체는 일회성입니다. 서버가 교체했지만 응답을 앱이 받지 못하면 이전 토큰 재사용은 401이므로 재로그인이 필요할 수 있습니다. 새 로그인으로 다른 기기의 갱신이 중단되는 것도 현재 계정당 1개 정책입니다. 여러 기기를 독립적으로 장기간 유지하려면 별도 세션 테이블 확장이 필요합니다.

## 배포

- 추가 환경변수 `REFRESH_TOKEN_TTL_SECONDS` 기본 1209600. 미설정 시 기본값 사용
- 허용 범위: 액세스 TTL 이상, 최대 7,776,000초(90일)
- users.refresh_token에는 원문 대신 해시 저장
- nullable users.refresh_token_expires_at 추가. 현재 mysql ddl-auto=update로 적용되며 배포 후 컬럼 확인
- 기존 JWT_SECRET·KAKAO_ADMIN_KEY·AWS 인증 설정 유지
- HTTP 본문·응답에 실제 토큰이 포함되므로 요청/응답 전체 로깅하지 않음

[자체 인증](local-auth-api.md) · [카카오 인증](auth-api.md) · [회원탈퇴](withdrawal-api.md)
