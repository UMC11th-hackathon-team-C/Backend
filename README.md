# 물듦 Backend

**무채색의 일상을 물들이다.** 오늘의 색을 일상에서 찾아 사진으로 인증하고, 도감에 모은 색을 조합해 내일의 색을 만드는 모바일 앱 **물듦**의 Spring Boot 백엔드입니다.

> UMC 11th 해커톤 Team C · 기능 설명은 develop 구현 기준이며, 운영 반영 여부는 main 배포 결과와 운영 Swagger를 확인합니다.

## 접속 주소

| 구분 | 주소 |
| --- | --- |
| API Base URL | `https://d7gtcp2pfwlq5.cloudfront.net` |
| Swagger UI | [API 문서 및 테스트](https://d7gtcp2pfwlq5.cloudfront.net/swagger-ui/index.html) |
| OpenAPI JSON | [API 명세 JSON](https://d7gtcp2pfwlq5.cloudfront.net/v3/api-docs) |
| 서버 상태 | [GET /health](https://d7gtcp2pfwlq5.cloudfront.net/health) |
| 프론트 저장소 | [Frontend](https://github.com/UMC11th-hackathon-team-C/Frontend) |

이 주소는 백엔드 API 서버입니다. 기본 경로(`/`)에 앱 화면을 제공하지 않으며, `/health` 정상 응답은 HTTP 200과 `{"status":"ok"}`입니다. Swagger는 현재 접속한 주소를 기준으로 API를 호출하므로 CloudFront에서는 HTTPS, 로컬에서는 localhost를 사용합니다.

## 팀원 및 연동 역할

| 이름 | 역할·담당 |
| --- | --- |
| 진저 | Backend · 카카오/자체 로그인·회원가입, 마이페이지, AWS 인프라·CI/CD |
| 환 | Backend · 홈·미션, 카메라 인증, 컬렉션·컬러 도감·색 조합 |
| 구민 | Frontend · 로그인·토큰 관리·마이페이지 |
| 리야 | Frontend · 홈·카메라 |
| 차밍 | Frontend · 컬렉션·컬러 도감 |

프론트는 Flutter 앱이며 서버와 HTTP API로 연결합니다. 앱 빌드와 EC2 서버 배포는 별도이며, 프론트 환경설정의 `BASE_URL`에 위 HTTPS 주소를 사용합니다. 화면 구현·앱 실행 방법은 프론트 저장소를 참고하세요.

## 주요 기능

| 영역 | 백엔드 동작 |
| --- | --- |
| 인증 | 카카오 토큰 검증·자동 가입, 자체 회원가입·로그인, 물듦 JWT 발급 |
| 마이페이지 | 내 정보·인증일·도감 개수 조회, 닉네임 중복 확인·최초 설정 |
| 오늘의 색 | KST 날짜 기준 미션 배정, 내일의 조합 색 예약 조회 |
| 사진 인증 | JPEG/PNG 검증 → Rekognition 색상 분석 → 성공한 사진만 S3 저장·미션/도감 반영 |
| 컬렉션 | 월별 인증 기록·상세 조회, 사진 삭제 후에도 인증 기록과 획득 색 유지 |
| 컬러 도감·조합 | 보유 색 조회, 서로 다른 색 7개당 조합 기회 1회, 하루 1회 조합 |
| 회원탈퇴 | 회원·미션·도감·기록된 S3 사진 삭제, 카카오 연결 해제, 기존 토큰 접근 차단 |

사진 판정은 기본적으로 전체·전경 대표색 최대 10개에서 목표 색 HSV 범위에 속하는 비율을 합산해 2% 이상이면 통과합니다. 응답의 대표색은 최대 5개이며 `matchedIndex`는 1부터 시작합니다. 임계값은 환경변수로 조정할 수 있습니다.

사진 인증은 파일당 **5MiB**, 요청 전체 **6MiB**, 이미지 최대 **2천만 픽셀** 제한을 적용합니다. 실패 판정에서는 S3에 업로드하지 않으며 같은 날 재시도할 수 있습니다. S3는 비공개로 유지하고 조회에는 기본 60분 유효한 Presigned GET URL을 반환합니다.

색 조합의 `saveToCollection=false`는 조합 기회를 사용하되 도감 저장·내일의 색 예약을 하지 않습니다. 요청 필드와 상세 동작은 [미션·컬러 API 문서](docs/mission-color-api.md)와 Swagger를 참고하세요.

## 기술 스택 및 운영 구조

| 영역 | 구성 |
| --- | --- |
| 언어·프레임워크 | Java 17, Spring Boot 3.5.16, Maven Wrapper |
| 데이터·인증 | Spring Data JPA, MySQL/RDS, H2, Spring Security, JWT |
| AWS | EC2, RDS, S3, Rekognition, CloudFront |
| 문서·자동화 | Springdoc OpenAPI, GitHub Actions CI/CD |

```mermaid
flowchart LR
    App[Flutter 앱] -->|HTTPS| CF[CloudFront]
    CF -->|HTTP 8080| Spring[EC2 · Spring Boot]
    Spring --> DB[(RDS · MySQL)]
    Spring -->|사진 Bytes 분석| Rek[Rekognition]
    Spring -->|인증 성공 사진 저장·조회 URL 발급| S3[(비공개 S3)]
```

EC2에서는 Java 17 JAR를 `muldeum.service`로 실행합니다. 현재 Nginx·Docker는 사용하지 않으며, CloudFront와 EC2 사이 구간은 HTTP입니다. EC2의 8080 포트는 CloudFront 원본 접속에 필요합니다. CloudWatch Omni는 이번 구성에 포함하지 않습니다.

EC2의 S3·Rekognition 호출은 IAM Role과 SDK 기본 인증(`DefaultCredentialsProvider`)을 사용합니다. 앱 사용자에게 AWS 역할을 부여하거나 프론트에 AWS 키를 전달하지 않습니다. 로컬 PC에서 실제 AWS를 호출하려면 별도로 승인된 개발용 인증이 필요합니다.

## API 목록

| 영역 | 메서드 | 경로 | 용도 |
| --- | --- | --- | --- |
| 상태 | GET | `/health` | 서버 상태 확인 |
| 인증 | POST | `/api/auth/kakao` | 카카오 로그인·자동 가입 |
| 인증 | POST | `/api/auth/signup` | 자체 회원가입·자동 로그인 |
| 인증 | POST | `/api/auth/login` | 자체 로그인 |
| 인증 | GET | `/api/auth/check-login-id` | 아이디 중복 확인 |
| 회원 | GET | `/api/users/check-nickname` | 닉네임 중복 확인 |
| 회원 | GET | `/api/users/me` | 내 정보·자동 로그인 확인 |
| 회원 | PATCH | `/api/users/me/nickname` | 최초 닉네임 설정 |
| 회원 | DELETE | `/api/users/me` | 복구 불가 회원탈퇴 |
| 미션 | GET | `/api/missions/today` | 오늘의 색·인증 상태 |
| 미션 | POST | `/api/missions/today/verify` | 사진 인증 (`multipart/form-data`, `image` 필드) |
| 컬렉션 | GET | `/api/collections/monthly` | 월별 인증 기록 |
| 컬렉션 | GET | `/api/collections/{missionId}` | 인증 기록 상세 |
| 컬렉션 | DELETE | `/api/collections/{missionId}/photo` | 인증 사진 삭제 |
| 도감 | GET | `/api/colors` | 보유 색·조합 가능 여부 |
| 도감 | GET | `/api/colors/{userColorId}` | 획득 색 상세 |
| 조합 | GET | `/api/colors/mix/preview` | 조합 미리보기 |
| 조합 | POST | `/api/colors/mix` | 조합 실행·저장/예약 |

`userColorId`는 회원의 도감 항목 ID, `colorId`는 색상 ID입니다. 조합 재료에는 `colorId`를 사용합니다. Query·Body·필수 여부·응답 예시·오류 코드는 아래 API 문서와 Swagger를 기준으로 확인합니다.

## 프론트 연동 규칙

### 공통 응답·토큰

`/health`를 제외한 API는 다음 구조를 사용합니다.

```json
{
  "isSuccess": true,
  "code": "COMMON200",
  "message": "요청에 성공했습니다.",
  "result": {}
}
```

- 회원가입은 HTTP **201**, 본문 성공 코드는 `COMMON200`입니다. 오류 응답의 `result`는 null입니다.
- 사진 인증 결과는 공통 성공 여부뿐 아니라 `result.isVerified`를 확인합니다.
- 카카오 SDK 액세스 토큰은 `/api/auth/kakao` 본문으로만 전달하고, 이후 인증에는 응답의 **물듦 JWT**를 사용합니다.
- 요청 헤더: `Authorization: Bearer <물듦 JWT>`. Swagger Authorize에는 토큰 값만 입력합니다.
- JWT 기본 유효기간은 3,600초이며 갱신 API는 없습니다. 앱 재실행 시 `/api/users/me`로 확인하고 `needsNickname`에 따라 최초 설정 또는 홈으로 이동합니다.
- 일반 인증 API의 401은 토큰 정리 후 재로그인으로 처리합니다. 네트워크 오류·5xx에서는 토큰을 곧바로 삭제하지 않습니다.

### 가입 정책

| 항목 | 백엔드 기준 |
| --- | --- |
| 신규 아이디·중복 확인 | 영문·숫자만 4~20자. 두 종류 혼합은 필수가 아님 |
| 아이디 대소문자 | 구분 없이 소문자 저장. 공백 자동 제거 없음 |
| 기존 계정 로그인 | 이전 규칙의 영문·숫자·`_`·`-` 4~50자도 계속 허용 |
| 비밀번호 | 8~64자, 영문·숫자 각각 필수. ASCII 특수문자 허용, 공백·한글 불가 |
| 닉네임 | 2~10자, 앞뒤 공백 불가, 자체·카카오 회원 전체에서 중복 불가 |

가입·로그인 성공 시 응답 토큰을 보관하고 홈으로 이동합니다. 카카오 신규 회원은 `needsNickname=true`이면 최초 닉네임 설정을 진행합니다. 닉네임 변경 API는 현재 제공하지 않습니다.

중복 확인의 `available=true`는 예약을 의미하지 않습니다. 최종 가입·닉네임 설정의 중복 오류(409)도 처리해야 합니다. 기존 테스트 계정을 유지하므로 프론트 로그인 입력을 신규 가입 규칙으로 제한하지 않습니다. 프론트 가입 화면에는 닉네임 한글 전용 검증이 있으나 백엔드는 한글만으로 제한하지 않으므로, 이 차이는 연동 시 확인합니다.

### 회원탈퇴

프론트에서 복구 불가 확인을 받은 뒤 `DELETE /api/users/me`를 호출합니다. 200과 `result.withdrawn=true`는 정리 완료를 의미하며 저장된 토큰·사용자 캐시를 지우고 로그인 화면으로 이동합니다.

카카오 회원은 서버의 `KAKAO_ADMIN_KEY`로 연결을 해제합니다. 외부 연동 실패 시 완료로 응답하지 않고, 처리 중 계정 접근을 차단한 상태로 기본 60초 간격 재시도합니다. 어드민 키 누락은 처리 시작 전에 거절합니다. [실패 처리·재시도·삭제 범위](docs/withdrawal-api.md)를 참고하세요.

## 로컬 실행 및 테스트

Java 17 이상 JDK를 설치하고 Backend 저장소 루트에서 실행합니다.

### Windows PowerShell

```powershell
$env:JWT_SECRET = [guid]::NewGuid().ToString('N') + [guid]::NewGuid().ToString('N')
$env:KAKAO_APP_ID = '1698090'
.\mvnw.cmd spring-boot:run
```

### macOS / Linux

```bash
export JWT_SECRET="$(openssl rand -hex 32)"
export KAKAO_APP_ID=1698090
./mvnw spring-boot:run
```

- 카카오 연동 없이 서버만 실행할 때는 `KAKAO_APP_ID`를 생략할 수 있습니다.
- `.env.example`은 참고용이며 Spring이 자동으로 로드하지 않습니다.
- 로컬 Swagger: `http://localhost:8080/swagger-ui/index.html`
- 로컬 health: `http://localhost:8080/health`

| 프로필 | DB | AWS 기본값 | 용도 |
| --- | --- | --- | --- |
| `local` (기본) | H2 인메모리 | 비활성화 | 로컬 개발·테스트. 이미지는 실제 픽셀로 분석하지만 사진 저장소는 가상 구현 |
| `mysql` | MySQL / RDS | 활성화 | DB 연결 개발·EC2 운영 |

`AWS_ENABLED`로 AWS 호출 여부를 별도 제어할 수 있습니다. `mysql` 프로필로 DB만 개발할 때는 `AWS_ENABLED=false`를 사용합니다. 로컬 H2 데이터는 앱 종료 시 유지되지 않습니다.

```powershell
# Windows
.\mvnw.cmd -B -ntp clean verify
```

```bash
# macOS / Linux
./mvnw -B -ntp clean verify
```

통합 테스트는 H2와 외부 연동 대체 구현을 사용합니다. 로컬 테스트 통과와 실제 AWS·카카오 연동 성공은 별도로 확인합니다.

## 운영 환경변수

| 변수 | 용도 |
| --- | --- |
| `SPRING_PROFILES_ACTIVE` | 운영은 `mysql` |
| `JWT_SECRET` | 최소 32바이트. 재시작 시 동일 값 유지 |
| `JWT_TTL_SECONDS` | JWT 유효기간, 기본 3600 |
| `KAKAO_APP_ID` | 카카오의 숫자 앱 ID |
| `KAKAO_ADMIN_KEY` | 카카오 회원탈퇴 연결 해제용 서버 전용 키 |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | MySQL/RDS 접속 |
| `AWS_ENABLED`, `AWS_REGION`, `AWS_S3_BUCKET` | AWS 호출 여부·리전·버킷 |
| `AWS_S3_PRESIGN_MINUTES` | 사진 조회 URL 유효기간, 기본 60분 |
| `REKOGNITION_MAX_COLORS`, `REKOGNITION_MIN_PIXEL_PERCENT` | 색상 분석 개수·허용 비율, 기본 10 / 2.0 |
| `APP_WITHDRAWAL_RETRY_ENABLED` | 실패한 탈퇴 정리 자동 재시도, 기본 true |

운영 변수는 EC2 서비스 환경에서 관리하며 키·비밀번호·실제 토큰·테스트 계정 로그인 정보는 저장소에 기록하지 않습니다. 카카오 어드민 키가 없으면 카카오 탈퇴는 `USER503`으로 거절됩니다. 배포 시 `users.withdrawal_requested` 컬럼 추가도 확인합니다.

## 패키지 구조

```text
com.muldeum.backend
├── MuldeumApplication.java
├── auth       # 카카오·자체 가입/로그인, JWT
├── color      # 컬러 도감·색 조합
├── global     # 공통 응답·예외·Security·Swagger·JPA 설정
├── health     # 헬스 체크
├── mission    # 오늘의 색·사진 인증·컬렉션
└── user       # 내 정보·닉네임·회원탈퇴
```

도메인별로 `controller/service/repository/dto/entity`를 두고 필요한 분석·저장소 구현은 `domain/infra` 등으로 분리합니다. S3·Rekognition 호출과 DB 트랜잭션을 분리해 외부 요청 중 DB 연결 점유를 줄입니다.

## 협업 및 CI/CD

- 최신 `develop`에서 작업 브랜치를 생성하고 변경사항은 PR로 반영합니다. 이슈와 PR을 연결해 완료 조건·검증 결과를 남깁니다.
- `develop`: 개발 통합. 팀원 1명 이상 승인 후 병합합니다.
- `main`: EC2 배포. `develop → main` PR을 **Merge commit**으로 병합합니다.
- **CI**: develop/main 대상 PR에서 Java 17 `clean verify` 자동 실행. 실제 RDS·AWS에는 접속하지 않습니다.
- **CD**: main 병합 후 JAR 빌드 → SSH 전송 → systemd 재시작 → health 확인. 실패 시 이전 JAR로 복구합니다.
- Maven 준비는 최대 3회 재시도하며, 실제 빌드·테스트 실패는 재시도로 숨기지 않습니다.
- JAR 복구는 DB 변경을 되돌리지 않습니다. 새 환경변수·DB 변경은 배포 전에 확인합니다.

## 상세 문서

- [자체 가입·로그인·마이페이지](docs/local-auth-api.md)
- [카카오 로그인·인증 환경변수](docs/auth-api.md)
- [미션·컬렉션·컬러 도감·조합](docs/mission-color-api.md)
- [회원탈퇴·오류·운영 준비](docs/withdrawal-api.md)
- [EC2·CloudFront·자동 배포](docs/deployment.md)
- [협업 가이드](CONTRIBUTING.md)
- [초기 Mock API 검증 기록 — 과거 구현 기록](docs/mock-api-validation.md)
- [기능 명세서](https://app.notion.com/p/c11c3afd86d782d48c72014b8c4d3d03)
- [ERDCloud](https://www.erdcloud.com/d/WkvWM8oRPzqJAbeJJ)
