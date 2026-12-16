# 물듦 Backend

오늘의 색을 일상에서 찾아 사진으로 인증하고, 도감에 모은 색을 조합해 내일의 색을 만드는 모바일 앱 **물듦**의 백엔드 저장소입니다.

## 팀원 소개

| 이름 | 담당 기능 |
| --- | --- |
| 진저 | SSO 로그인/회원가입, 마이페이지, 클라우드 인프라(AWS) |
|  환  | 카메라/색깔 API(핵심 기능) |

## 기술 스택

- Java 17 이상, Spring Boot, Maven

## 로컬 실행

Java JDK를 설치한 뒤 저장소 최상위 폴더에서 실행합니다.

```powershell
.\mvnw.cmd spring-boot:run
```

macOS와 Linux에서는 `./mvnw spring-boot:run`을 사용합니다.

| 확인 항목 | 로컬 주소 |
| --- | --- |
| 헬스 체크 | [GET /health](http://localhost:8080/health) |
| Swagger UI | [Swagger UI](http://localhost:8080/swagger-ui/index.html) |
| OpenAPI JSON | [/v3/api-docs](http://localhost:8080/v3/api-docs) |

`GET /health`의 정상 응답은 HTTP 200과 `{"status":"ok"}`입니다.

## 패키지 구조

`src/main/java/com/muldeum/backend` 아래에서 기능 도메인별로 패키지를 나눕니다. 각 도메인 안에는 `controller`, `service`, `repository`, `dto`를 둡니다.

```text
com.muldeum.backend
├── MuldeumApplication.java
└── health
    ├── controller
    ├── service
    ├── repository
    └── dto
```

## 프로젝트 문서

- [기능 명세서](https://app.notion.com/p/c11c3afd86d782d48c72014b8c4d3d03)
- [ERDCloud 데이터베이스 설계](https://www.erdcloud.com/d/WkvWM8oRPzqJAbeJJ)
- [프론트엔드 저장소](https://github.com/UMC11th-hackathon-team-C/Frontend)

## 브랜치 운영

- `main`은 EC2 배포용입니다.
- `develop`은 개발 통합용입니다.
- 작업을 이슈에 등록한 뒤 `develop`에서 작업 브랜치를 만들고, `develop`으로 PR을 올립니다.
- `main`과 `develop`은 팀원 한 명의 승인을 받은 PR로 병합합니다. 배포할 때는 `develop`에서 `main`으로 PR을 올립니다.

## PR 작성

- PR 생성 전 `develop` 브랜치의 최신 내용을 반영합니다.
- PR 제목은 작업 내용을 명확하게 작성합니다.
- PR 본문에는 작업 내용 및 변경 사항을 작성합니다.
- 충돌(Conflict)이 없는 상태에서 Merge를 진행합니다.

## 커밋 유형

| Type | Description |
| --- | --- |
| `feat` | 새로운 기능 추가 |
| `fix` | 버그 수정 |
| `refactor` | 코드 리팩토링 |
| `style` | 코드 스타일 변경 (기능 변경 없음) |
| `design` | UI 디자인 변경 |
| `docs` | 문서 수정 |
| `chore` | 빌드 및 설정 변경 |
| `test` | 테스트 코드 작성 |

