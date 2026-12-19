# 자체 회원가입 · 로그인 API 명세

상태: 구현 및 로컬 검증 대상. 카카오 공통 인증 PR #13에 의존합니다. 노션 작성과 배포는 별도 단계입니다.

## 확정 정책

- 이메일이 아닌 **아이디**로 가입하고 로그인합니다. 이메일 인증은 제공하지 않습니다.
- 기존 계정 로그인: 이전 정책의 영문·숫자·`_`·`-`, 4~50자 아이디도 계속 허용합니다. 로그인 화면은 신규 가입 규칙으로 기존 계정을 차단하지 않습니다.
- 신규 가입·중복 확인 아이디: 영문·숫자만, 4~20자. 대소문자를 구분하지 않고 소문자로 저장합니다. 앞뒤 공백을 자동 제거하지 않습니다.
- 비밀번호: 8~64자, 영문·숫자 각각 최소 1개. ASCII 특수문자 허용, 공백·한글·이모지는 불가합니다. 대소문자를 구분합니다. BCrypt 해시로 저장하고 응답에 포함하지 않습니다.
- 닉네임: 2~10자, 앞뒤 공백 불가, 자체·카카오 회원 전체에서 중복 불가. 기존 닉네임 설정 규칙을 사용합니다.
- 가입 성공 시 자동 로그인합니다. 닉네임을 함께 받으므로 `needsNickname=false`입니다.
- 카카오와 자체 계정을 자동으로 연결하거나 변환하지 않습니다.
- 중복 확인 결과가 사용 가능이어도 저장 시 최종 검사합니다. 동시에 가입해도 DB UNIQUE 제약으로 중복을 막습니다.

## 공통 형식

모든 API에 Path 파라미터는 없습니다. 본문이 있는 요청은 `Content-Type: application/json`입니다. 가입·로그인·중복 확인은 JWT 없이 호출합니다. 내 정보 조회는 `Authorization: Bearer {물듦 accessToken}`이 필요합니다.

응답 필드:

| 필드 | 자료형 | 설명 | 예시 |
| --- | --- | --- | --- |
| isSuccess | Boolean | 성공 여부 | true |
| code | String | 서비스 코드 | COMMON200 |
| message | String | 안내 메시지 | 요청에 성공했습니다. |
| result | Object 또는 null | 성공 결과, 실패 시 null | 아래 API 참고 |

### GET /api/auth/check-login-id

아이디 중복 확인. Header: 없음. Body: 없음.

| Query | 자료형 | 필수 | 설명 | 예시 |
| --- | --- | --- | --- | --- |
| loginId | String | O | 위 아이디 규칙 적용 | Ginger |

성공 HTTP 200:

```json
{"isSuccess":true,"code":"COMMON200","message":"요청에 성공했습니다.","result":{"available":true}}
```

`result.available`은 Boolean입니다. 중복이면 HTTP 200에 false를 반환하고 프론트가 “이미 사용 중이에요”를 표시합니다. 필수 Query 누락·형식 오류는 HTTP 400, COMMON400입니다.

### GET /api/users/check-nickname

닉네임 중복 확인. Header: 없음. Body: 없음.

| Query | 자료형 | 필수 | 설명 | 예시 |
| --- | --- | --- | --- | --- |
| nickname | String | O | 2~10자, 앞뒤 공백 불가 | 진저 |

응답은 아이디 확인과 같은 `result.available: Boolean`입니다. 성공 HTTP 200, 잘못된 입력은 HTTP 400 COMMON400입니다. 자체 가입·카카오 최초 닉네임 설정에서 공통 사용합니다.

### POST /api/auth/signup

자체 가입 및 물듦 토큰 발급. Query: 없음.

| Body | 자료형 | 필수 | 설명 | 예시 |
| --- | --- | --- | --- | --- |
| loginId | String | O | 아이디 규칙 적용, 이메일 불가 | ginger |
| password | String | O | 비밀번호 규칙 적용 | Example1234! |
| nickname | String | O | 닉네임 규칙 적용 | 진저 |

```json
{"loginId":"ginger","password":"Example1234!","nickname":"진저"}
```

성공 HTTP **201**:

```json
{"isSuccess":true,"code":"COMMON200","message":"요청에 성공했습니다.","result":{"accessToken":"물듦 JWT","tokenType":"Bearer","expiresIn":3600,"needsNickname":false}}
```

| result 필드 | 자료형 | 설명 | 예시 |
| --- | --- | --- | --- |
| accessToken | String | 물듦 서비스 토큰 | eyJ... |
| tokenType | String | 인증 방식 | Bearer |
| expiresIn | Integer(int64) | 남은 유효기간(초), 설정에 따라 변경 | 3600 |
| needsNickname | Boolean | 닉네임 설정 필요 여부 | false |

프론트는 토큰을 안전하게 저장하고 홈으로 이동합니다. 비밀번호 확인 입력은 프론트에서 검사하며 서버로 보내지 않습니다. 응답 유실 후 같은 가입 요청을 다시 보내면 중복 409가 될 수 있으므로 로그인으로 재시도합니다.

### POST /api/auth/login

자체 로그인. Query: 없음.

| Body | 자료형 | 필수 | 설명 | 예시 |
| --- | --- | --- | --- | --- |
| loginId | String | O | 가입한 아이디, 대소문자 구분 없음 | GINGER |
| password | String | O | 8~64자 ASCII, 공백 불가. 가입 비밀번호와 일치해야 함 | Example1234! |

```json
{"loginId":"ginger","password":"Example1234!"}
```

성공 HTTP **200**, 응답 필드·자료형은 가입의 토큰 응답과 동일합니다. 존재하지 않는 아이디와 비밀번호 불일치는 같은 HTTP 401·LOCAL401로 응답합니다. 필드 누락·형식 오류는 HTTP 400입니다.

## 마이페이지 및 자동 로그인

기존 `GET /api/users/me`를 재사용합니다. 자체·카카오 회원 모두 같은 물듦 JWT로 호출합니다. Path/Query/Body 없음.

```json
{"isSuccess":true,"code":"COMMON200","message":"요청에 성공했습니다.","result":{"userId":1,"nickname":"진저","verifiedDayCount":0,"colorCount":0,"needsNickname":false}}
```

| result 필드 | 자료형 | 설명 | 예시 |
| --- | --- | --- | --- |
| userId | Integer(int64) | 회원 식별자 | 1 |
| nickname | String 또는 null | 카카오 최초 설정 전에는 null | 진저 |
| verifiedDayCount | Integer(int64) | 인증 완료된 일별 미션 개수 | 0 |
| colorCount | Integer(int64) | 도감의 중복 제외 색 개수 | 0 |
| needsNickname | Boolean | true면 닉네임 설정으로 이동 | false |

앱 시작 시 저장된 액세스 토큰으로 조회하고 200이면 needsNickname에 따라 홈/설정으로 이동합니다. 401이면 먼저 POST /api/auth/refresh로 갱신한 뒤 내 정보를 재조회합니다. 갱신도 REFRESH401이면 두 토큰을 삭제하고 로그인 화면으로 이동합니다.

## 오류 계약

| API | HTTP | code | 조건 | message |
| --- | --- | --- | --- | --- |
| 가입·로그인·중복 확인 | 400 | COMMON400 | 필수 값 누락·형식·길이 조건 위반 | 검증 메시지 |
| 가입·로그인 | 400 | COMMON400 | 깨진 JSON | 요청 JSON 형식이 올바르지 않습니다. |
| 회원가입 | 409 | AUTH409 | 아이디 중복(대소문자 무관) | 이미 사용 중이에요 |
| 회원가입 | 409 | USER409 | 닉네임 중복 | 이미 사용 중이에요 |
| 로그인 | 401 | LOCAL401 | 없는 아이디·비밀번호 불일치 | 아이디 또는 비밀번호가 맞지 않아요 |
| 내 정보 조회 | 401 | COMMON401 | JWT 없음·만료·변조·회원 없음 | 인증이 필요합니다. |

실패 예시:

```json
{"isSuccess":false,"code":"LOCAL401","message":"아이디 또는 비밀번호가 맞지 않아요","result":null}
```

가입·로그인 요청 DTO는 toString에서 값을 숨깁니다. 요청 본문과 토큰을 별도로 로그에 남기지 마세요.

## 로그아웃 및 회원 탈퇴 정책

로그아웃은 프론트에서 물듦 토큰을 삭제하고 로그인 화면으로 이동하는 기존 F102 방식입니다. 서버에서 기존 JWT를 즉시 폐기하는 API는 현재 없습니다.

사용자 확정 탈퇴 정책: **계정, 모든 사진, 도감을 삭제하며 되돌릴 수 없습니다.** 카카오 회원은 카카오 연결도 해제하고, 자체 회원은 자체 로그인 자격을 삭제합니다. 프론트는 삭제 안내/확인 모달을 제공하고, 성공 후 물듦 토큰과 카카오 SDK의 저장된 인증 상태를 정리하고 로그인 화면으로 이동합니다. 회원 탈퇴는 계정 인증 방식에 맞게 처리하며 다른 독립 계정을 함께 삭제하는 의미는 아닙니다.

실제 탈퇴 API는 이번 구현에 포함하지 않습니다. S3 사진 삭제·DB 외래 키 삭제 순서·카카오 연결 해제 및 부분 실패 재시도까지 처리한 뒤 제공해야 합니다. 프론트는 탈퇴 API 성공 전에 성공 화면이나 로컬 정보 삭제를 먼저 실행하지 않습니다.

## 프론트 전달 사항 및 검증

- 아이디는 이메일 입력 모드 대신 일반 텍스트 입력을 사용합니다. 영문 대소문자는 동일 아이디로 취급합니다.
- 가입 성공 코드는 201, 로그인은 200입니다. 두 경우 모두 같은 토큰 응답을 사용합니다.
- 중복 확인 버튼은 200의 available로 안내합니다. 저장 시 409는 code로 아이디/닉네임 입력란을 구분합니다.
- 닉네임 편집은 제공하지 않습니다. PATCH /api/users/me/nickname은 기존 카카오 최초 설정에만 사용합니다.
- 통합 테스트는 실제 Spring Security/JWT/BCrypt/H2를 사용합니다. 실제 RDS 및 모바일 연결은 후속 검증입니다.
- 서버 제출 가이드의 Header/Path/Query/Body·자료형·필수 여부·성공/오류 규격을 이 문서와 Swagger에 기재합니다. 노션 작성·게시와 배포 확인은 별도입니다.


## 로그인 유지 추가 필드

자체 가입·로그인 성공 응답에 `result.refreshToken`(String)과 `result.refreshExpiresIn`(Number, 기본 1209600초)이 추가됩니다. 기존 필드는 유지합니다. POST /api/auth/refresh로 토큰 쌍을 교체하고 POST /api/auth/logout으로 갱신 세션을 폐기합니다. 두 API에는 Authorization 헤더를 넣지 않습니다. [요청·응답·오류·프론트 인터셉터 변경사항](refresh-token-api.md)을 참고하세요.
