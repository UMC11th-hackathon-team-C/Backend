# 물듦 Backend

**무채색의 일상을 물들이다.** 오늘의 색을 일상에서 찾아 사진으로 인증하고, 모은 색을 조합해 내일의 미션을 예약하는 물듦의 Spring Boot 백엔드입니다.

이 문서는 현재 `main` 구현을 기준으로 실행 환경과 저장소 구조를 설명합니다. 협업 규칙은 [CONTRIBUTING.md](CONTRIBUTING.md)를 참고하세요.

## 서버 및 API 문서

| 구분 | 주소 |
| --- | --- |
| API Base URL | `https://d7gtcp2pfwlq5.cloudfront.net` |
| Swagger UI | [운영 API 문서·테스트](https://d7gtcp2pfwlq5.cloudfront.net/swagger-ui/index.html) |
| OpenAPI JSON | [API 명세 JSON](https://d7gtcp2pfwlq5.cloudfront.net/v3/api-docs) |
| 상태 확인 | [GET /health](https://d7gtcp2pfwlq5.cloudfront.net/health) |

`/health`는 HTTP 200과 `{"status":"ok"}`를 반환합니다. 기본 경로 `/`에는 앱 화면을 제공하지 않습니다. Swagger는 접속한 서버 주소를 기준으로 API를 호출합니다.

## 기술 스택

| 영역 | 구성 |
| --- | --- |
| 언어·빌드 | Java 17, Maven Wrapper |
| 서버 | Spring Boot 3.5.16, Spring Web |
| 데이터 | Spring Data JPA, MySQL / AWS RDS, H2 |
| 인증 | Spring Security, JWT, BCrypt, 카카오 로그인 |
| AWS | EC2, S3, Rekognition, CloudFront |
| 문서·자동화 | Springdoc OpenAPI, GitHub Actions CI/CD |

## 로컬 실행

### 1. 준비

- **JDK 17**: CI·운영과 같은 버전을 권장합니다. `java -version`으로 확인합니다.
- Git과 인터넷 연결: 최초 실행 시 Maven Wrapper와 의존성을 내려받습니다. Maven은 별도로 설치하지 않아도 됩니다.
- 기본 `local` 프로필은 H2와 로컬 분석기를 사용하므로 MySQL·AWS 계정 없이 실행할 수 있습니다.

```bash
git clone https://github.com/UMC11th-hackathon-team-C/Backend.git
cd Backend
```

### 2. 환경변수 설정 및 실행

저장소 루트에서 실행합니다. `JWT_SECRET`은 최소 32 UTF-8 바이트가 필요합니다. 아래 명령은 로컬 개발용 값을 생성합니다.

**Windows PowerShell**

```powershell
$env:SPRING_PROFILES_ACTIVE = 'local'
$env:AWS_ENABLED = 'false'
$secretBytes = New-Object byte[] 32
$random = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$random.GetBytes($secretBytes)
$env:JWT_SECRET = [Convert]::ToBase64String($secretBytes)
$random.Dispose()
.\mvnw.cmd spring-boot:run
```

**macOS / Linux**

```bash
export SPRING_PROFILES_ACTIVE=local
export AWS_ENABLED=false
export JWT_SECRET="$(openssl rand -hex 32)"
./mvnw spring-boot:run
```

[.env.example](.env.example)은 설정 예시이며 Spring이 자동으로 읽지 않습니다. 터미널 환경변수나 IDE 실행 설정에 값을 주입하세요. 서버를 재시작할 때 JWT 서명을 유지하려면 같은 `JWT_SECRET`을 사용합니다.

### 3. 실행 확인

- Health: `http://localhost:8080/health`
- Swagger: `http://localhost:8080/swagger-ui/index.html`
- 종료: 실행한 터미널에서 `Ctrl+C`

로컬 분석기는 실제 이미지 픽셀을 분석하지만, 사진 저장소는 가상 구현입니다. 로컬 사진 URL은 실제 다운로드 주소가 아닙니다. H2 데이터는 앱 종료 시 사라집니다.

### MySQL 연결로 개발하기

먼저 MySQL에 데이터베이스와 접속 가능한 사용자를 준비합니다. 예를 들어 DB 이름을 `muldeum_db`로 만들었다면 다음과 같이 설정합니다. `JWT_SECRET`은 앞 단계와 동일하게 준비합니다.

```powershell
$env:SPRING_PROFILES_ACTIVE = 'mysql'
$env:DB_URL = 'jdbc:mysql://localhost:3306/muldeum_db?serverTimezone=Asia/Seoul&characterEncoding=UTF-8'
$env:DB_USERNAME = 'your_db_user'
$env:DB_PASSWORD = 'your_db_password'
$env:AWS_ENABLED = 'false'
.\mvnw.cmd spring-boot:run
```

macOS/Linux에서는 같은 변수들을 `export 변수=값` 형태로 주입합니다.

| 프로필 | DB | AWS 기본값 |
| --- | --- | --- |
| `local` (기본) | H2 인메모리 | `false` |
| `mysql` | `DB_URL`로 지정한 MySQL/RDS | `true` |

DB만 연결해서 개발할 때는 `AWS_ENABLED=false`를 명시합니다. 두 프로필 모두 현재 `ddl-auto=update`를 사용하며, 기본 12색은 서버 시작 시 적재되고 기존 색 이름은 HEX 기준으로 동기화됩니다.

### 환경변수

전체 예시는 [.env.example](.env.example), 실제 기본값은 [application.yml](src/main/resources/application.yml)을 참고하세요.

| 변수 | 용도·기본값 |
| --- | --- |
| `SPRING_PROFILES_ACTIVE` | `local` / `mysql`, 기본 `local` |
| `JWT_SECRET` | 서버 실행 필수, 최소 32 UTF-8 바이트 |
| `JWT_TTL_SECONDS` | 액세스 토큰 유효기간, 기본 `3600`초 |
| `REFRESH_TOKEN_TTL_SECONDS` | 갱신 토큰 유효기간, 기본 `1209600`초(14일) |
| `KAKAO_APP_ID` | 실제 카카오 로그인에 필요한 숫자 앱 ID. Native App Key와 다름 |
| `KAKAO_ADMIN_KEY` | 카카오 회원탈퇴 연결 해제용 서버 전용 키 |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | `mysql` 프로필 접속 정보 |
| `AWS_ENABLED` | 실제 S3·Rekognition 사용 여부 |
| `AWS_REGION`, `AWS_S3_BUCKET` | 실제 AWS 연동에 사용할 리전·버킷 |
| `AWS_S3_PRESIGN_MINUTES` | 사진 조회 URL 유효기간, 기본 `60`분 |
| `REKOGNITION_MAX_COLORS` | AWS 대표색 개수, 기본 `10` |
| `REKOGNITION_MIN_PIXEL_PERCENT` | 색 인증 최소 비중, 기본 `2.0`% |
| `APP_WITHDRAWAL_RETRY_ENABLED` | 실패한 탈퇴 정리 재시도, 기본 `true` |

카카오 키 없이도 자체 로그인과 로컬 미션 개발은 가능합니다. 실제 AWS 호출은 SDK 기본 인증을 사용합니다. EC2에서는 연결된 IAM Role을 사용하고, 개발 PC에서는 별도로 허용된 개발용 인증이 필요합니다. 실제 비밀값은 저장소에 기록하지 않습니다.

## 빌드와 테스트

**Windows PowerShell**

```powershell
.\mvnw.cmd -B -ntp clean verify
.\mvnw.cmd -B -ntp "-Dtest=MissionServiceColorFallbackTest" test
```

**macOS / Linux**

```bash
./mvnw -B -ntp clean verify
./mvnw -B -ntp -Dtest=MissionServiceColorFallbackTest test
```

`clean verify`는 테스트와 실행 가능한 JAR 생성을 수행합니다. 결과는 `target/backend-0.1.0-SNAPSHOT.jar`, 테스트 보고서는 `target/surefire-reports/`에 생성됩니다.

```bash
java -jar target/backend-0.1.0-SNAPSHOT.jar
```

JAR 실행에도 앞서 설명한 환경변수가 필요합니다. 자동 테스트는 H2와 모의 외부 연동을 사용하므로 실제 AWS·카카오 SDK 연동 검증과 구분합니다.

## 저장소 및 패키지 구조

```text
Backend/
├── .github/workflows/     # PR CI, main EC2 배포
├── .mvn/                 # Maven Wrapper 설정
├── docs/                 # 도메인별 API·배포 문서
├── scripts/deploy.sh      # JAR 교체·서비스 재시작·health·복구
├── src/
│   ├── main/
│   │   ├── java/com/muldeum/backend/
│   │   │   ├── MuldeumApplication.java
│   │   │   ├── auth/     # 카카오·자체 인증, 토큰 발급·갱신·로그아웃
│   │   │   ├── color/    # 기본 색상표, 도감, 조합권·조합
│   │   │   ├── global/   # 공통 응답·예외·Security·Swagger·시간 설정
│   │   │   ├── health/   # 서버 상태 확인
│   │   │   ├── mission/  # 오늘의 색, 사진 인증, 컬렉션
│   │   │   └── user/     # 내 정보·닉네임·회원탈퇴
│   │   └── resources/application.yml
│   └── test/java/com/muldeum/backend/
├── .env.example
├── pom.xml
├── mvnw / mvnw.cmd
├── README.md
└── CONTRIBUTING.md
```

기능 도메인 내부에 필요한 `controller/service/repository/dto/entity`를 둡니다. 색 판정·조합 규칙은 `domain`, AWS·로컬 분석과 저장소 구현은 `infra`, 초기화는 `config` 등으로 나눕니다. 미션의 짧은 DB 트랜잭션은 `MissionTxService`에서 처리합니다.

## 현재 구현

| 영역 | 동작 |
| --- | --- |
| 인증 | 카카오 토큰 검증·자동 가입, 자체 가입·로그인, 액세스·리프레시 토큰 발급·갱신·로그아웃 |
| 회원 | 내 정보·인증일·도감 개수 조회, 닉네임 중복 확인·최초 설정(1~6자), 회원탈퇴 |
| 미션·인증 | KST 기준 오늘의 색 배정·내일 예약, 이미지 검사·색 판정, 성공 시 사진·인증 기록·도감 저장 |
| 컬렉션 | 월별 인증 완료 기록·상세 조회, 사진 삭제 후에도 인증 기록·도감 유지 |
| 도감·조합 | 인증된 색 조회, 누적 인증 7일당 조합권 1회, 조합으로 내일 미션 예약 |

조합권은 미사용 시 누적되고 하루 1회 사용할 수 있습니다. 조합 예약 미션의 인증일도 누적 일수에 포함하며, 인증된 색 2종류가 있어야 조합할 수 있습니다. 조합 결과는 즉시 도감에 등록되지 않고 예약일의 사진 인증 성공 후 등록됩니다.

사진은 JPEG/PNG 파일당 **5MiB**, 요청 전체 **6MiB**, 최대 **2천만 픽셀**을 허용합니다. 투명 PNG는 **AWS 호출 전 흰 배경에 합성한 동일 이미지**로 분석·재검증·저장합니다. AWS가 실패로 판정하면 원본 픽셀 기반 대표색으로 한 번 재검증하며, 성공한 사진만 S3에 저장합니다. 응답 대표색은 최대 5개, `matchedIndex`는 1부터 시작합니다. S3 조회 URL은 기본 60분 유효합니다.

인증 API는 물듦 액세스 JWT를 `Authorization: Bearer <accessToken>`에 사용합니다. 액세스 토큰은 기본 1시간, 리프레시 토큰은 기본 14일이며 갱신 시 둘 다 교체합니다. 계정당 최신 갱신 세션 1개를 유지합니다. Swagger Authorize에는 액세스 토큰 값만 입력합니다.

## API와 상세 문서

`/health` 이외의 API는 `isSuccess/code/message/result` 공통 응답을 사용합니다. 사진 인증은 요청 성공 여부와 별도로 `result.isVerified`를 확인합니다.

| 영역 | 주요 경로 | 상세 명세 |
| --- | --- | --- |
| 카카오 인증·프로필 | `POST /api/auth/kakao`, `GET /api/users/me`, `PATCH /api/users/me/nickname` | [카카오·인증](docs/auth-api.md) |
| 자체 인증·중복 확인 | `POST /api/auth/signup`, `POST /api/auth/login`, `GET /api/auth/check-login-id`, `GET /api/users/check-nickname` | [자체 가입·로그인](docs/local-auth-api.md) |
| 세션 | `POST /api/auth/refresh`, `POST /api/auth/logout` | [토큰 갱신·로그아웃](docs/refresh-token-api.md) |
| 미션·사진 | `GET /api/missions/today`, `POST /api/missions/today/verify` | [미션·컬러 API](docs/mission-color-api.md) |
| 컬렉션 | `GET /api/collections/monthly`, `GET /api/collections/{missionId}`, `DELETE /api/collections/{missionId}/photo` | [미션·컬러 API](docs/mission-color-api.md) |
| 도감·조합 | `GET /api/colors`, `GET /api/colors/{userColorId}`, `GET /api/colors/mix/preview`, `POST /api/colors/mix` | [미션·컬러 API](docs/mission-color-api.md) |
| 회원탈퇴 | `DELETE /api/users/me` | [탈퇴·실패 처리](docs/withdrawal-api.md) |

## 운영 및 CI/CD

```mermaid
flowchart LR
    Client[API 클라이언트] -->|HTTPS| CF[CloudFront]
    CF -->|HTTP 8080| App[EC2 · Spring Boot]
    App --> DB[(RDS · MySQL)]
    App --> Rek[Rekognition]
    App --> S3[(비공개 S3)]
```

- **CI**: `develop/main` 대상 PR에서 Java 17·`local`·`AWS_ENABLED=false`로 `clean verify` 실행.
- **CD**: `main` push 시 빌드·테스트 → JAR 전송 → `muldeum.service` 재시작 → health 확인. 문서 PR도 main 병합 시 현재 CD가 실행됩니다.
- 배포 실패 시 이전 JAR로 복구하며, DB 변경은 되돌리지 않습니다.
- EC2는 Java 17 JAR와 systemd를 사용합니다. 운영 환경변수는 서비스의 `/etc/muldeum.env`에서 관리합니다.
- GitHub 배포 Secrets: `EC2_HOST`, `EC2_USER`, `EC2_SSH_KEY`, `EC2_KNOWN_HOSTS`.

자세한 운영 준비와 배포 절차는 [배포 문서](docs/deployment.md), 브랜치·PR 규칙은 [협업 가이드](CONTRIBUTING.md)를 참고하세요.

## 팀 및 참고

| 담당 | 구성 |
| --- | --- |
| Backend | 진저 — 인증·회원·AWS·CI/CD / 환 — 미션·사진 인증·컬렉션·색 조합 |
| Frontend | 구민·리야·차밍 — Flutter ([프론트 저장소](https://github.com/UMC11th-hackathon-team-C/Frontend)) |

프론트는 별도 저장소에서 작업하며 이 서버의 HTTP API를 사용합니다. 화면·앱 실행 방식은 프론트 저장소를 참고하세요.

- [기능 명세서](https://app.notion.com/p/c11c3afd86d782d48c72014b8c4d3d03)
- [ERDCloud](https://www.erdcloud.com/d/WkvWM8oRPzqJAbeJJ)
