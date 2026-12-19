# 물듦 Backend

오늘의 색을 일상에서 찾아 사진으로 인증하고, 도감에 모은 색을 조합해 내일의 색을 만드는 모바일 앱 **물듦**의 백엔드 저장소입니다.

## 팀원 소개

| 이름 | 담당 기능                                                   |
| ---- | ----------------------------------------------------------- |
| 진저 | SSO·자체 로그인/회원가입, 마이페이지, 클라우드 인프라(AWS) |
| 환   | 카메라·색상 API(핵심 기능)                                 |

## 기술 스택

- **Language & Framework**: Java 17, Spring Boot 3.5, Maven
- **Data & Security**: Spring Data JPA, Spring Security, JWT, MySQL(운영), H2(로컬)
- **Cloud & AI**: AWS EC2, RDS, S3, Amazon Rekognition
- **API Docs & CD**: Springdoc OpenAPI(Swagger UI), GitHub Actions

## 로컬 실행

Java 17 이상 JDK를 설치한 뒤 저장소 최상위 폴더에서 실행합니다. 기본 프로필(`local`)은 H2 인메모리 DB를 사용합니다.

### Windows (PowerShell 5.1)

```powershell
$env:JWT_SECRET = [guid]::NewGuid().ToString('N') + [guid]::NewGuid().ToString('N')
$env:KAKAO_APP_ID = '1698090' # 물듦의 숫자 앱 ID. 다른 앱을 사용하면 실제 숫자로 변경
.\mvnw.cmd spring-boot:run
```

### macOS / Linux

```bash
export JWT_SECRET="$(openssl rand -hex 32)"
export KAKAO_APP_ID=1698090 # 물듦의 숫자 앱 ID. 다른 앱을 사용하면 실제 숫자로 변경
./mvnw spring-boot:run
```

- 카카오 연동 없이 서버만 확인할 때는 `KAKAO_APP_ID` 설정을 생략할 수 있습니다.
- `JWT_SECRET`은 UTF-8 기준 32바이트 이상이어야 하며, EC2 운영 환경에서는 재시작해도 동일한 값을 유지해야 합니다.
- `.env.example`은 참고용이며 자동 로드되지 않습니다. 자세한 내용은 [카카오 로그인 API 및 실행 환경변수](docs/auth-api.md)를 확인하세요.

| 확인 항목    | 로컬 주소                                                |
| ------------ | -------------------------------------------------------- |
| 헬스 체크    | [GET /health](http://localhost:8080/health)               |
| Swagger UI   | [Swagger UI](http://localhost:8080/swagger-ui/index.html) |
| OpenAPI JSON | [/v3/api-docs](http://localhost:8080/v3/api-docs)         |

`GET /health`의 정상 응답은 HTTP 200과 `{"status":"ok"}`입니다.

## 실행 프로필 및 AWS 연동

| 프로필           | 데이터베이스         | AWS 연동 기본값 (`app.aws.enabled`)        | 용도                             |
| ---------------- | -------------------- | -------------------------------------------- | -------------------------------- |
| `local` (기본) | H2 인메모리          | `false` (로컬 이미지 분석 + 가상 저장소)   | 로컬 개발 및 API 테스트          |
| `mysql`        | MySQL(EC2에서는 RDS) | `true` (EC2 IAM Role 기반 S3·Rekognition) | MySQL 연결 개발 및 EC2 운영 배포 |

- `local`·`mysql`은 데이터베이스 설정을 구분하며, AWS 실제 호출 여부는 `AWS_ENABLED`(`app.aws.enabled`) 환경변수로 독립 제어합니다. 로컬 PC에서 `mysql` 프로필로 DB만 테스트할 때는 `AWS_ENABLED=false`로 설정할 수 있습니다.
- EC2 운영 환경에서는 리전 `us-east-1`, 버킷 `gccloud-3rd-11-344381301770-us-east-1-an`과 EC2에 연결된 IAM Role을 SDK 기본 인증(`DefaultCredentialsProvider`)으로 사용합니다. 코드나 환경변수 파일에 AWS Access Key / Secret Key를 작성하지 않습니다.
- S3 버킷은 비공개 상태를 유지하며, 인증 사진 조회 응답에는 60분간 유효한 Presigned GET URL이 반환됩니다.

## 패키지 구조

`src/main/java/com/muldeum/backend` 아래에서 기능 도메인별로 패키지를 나눕니다. 각 도메인 안에는 `controller`, `service`, `repository`, `dto`, `entity`를 둡니다.

```text
com.muldeum.backend
├── MuldeumApplication.java
├── auth        # 카카오·자체 회원가입/로그인, JWT 발급
├── color       # 컬러 도감 조회, 색조합
├── global      # 공통 응답, 예외 처리, Security/Swagger/JPA 설정
├── health      # 헬스 체크
├── mission     # 오늘의 색, 사진 인증, 컬렉션 조회/삭제
└── user        # 회원 프로필, 닉네임 중복 확인/최초 설정
```

## 프로젝트 문서

- [자체 회원가입·로그인 및 마이페이지 API 명세](docs/local-auth-api.md)
- [카카오 로그인 API 및 실행 환경변수](docs/auth-api.md)
- [EC2 자동 배포 가이드](docs/deployment.md)
- [Mock API 검증 기록](docs/mock-api-validation.md)
- [협업 가이드 (CONTRIBUTING)](CONTRIBUTING.md)
- [기능 명세서](https://app.notion.com/p/c11c3afd86d782d48c72014b8c4d3d03)
- [ERDCloud 데이터베이스 설계](https://www.erdcloud.com/d/WkvWM8oRPzqJAbeJJ)
- [프론트엔드 저장소](https://github.com/UMC11th-hackathon-team-C/Frontend)
- [미션·컬렉션·컬러 도감 API 명세](docs/mission-color-api.md)

## 브랜치 운영

- `main`: EC2 운영 배포 브랜치 (푸시 시 GitHub Actions 자동 배포)
- `develop`: 개발 통합 브랜치
- 이슈 등록 후 `develop`에서 작업 브랜치를 생성하고 `develop`으로 PR을 올립니다.
- `develop`은 팀원 1명 이상의 승인을 받은 PR로 병합하며, `main` 배포(`develop` → `main`)는 EC2 배포 확인을 위해 승인 없이 **Merge commit**으로 셀프 병합할 수 있습니다.
