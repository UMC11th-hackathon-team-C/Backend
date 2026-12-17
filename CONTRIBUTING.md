
# 물듦 백엔드 협업 가이드

## 브랜치와 이슈

- 작업 전에 GitHub 이슈를 생성하고 완료 조건을 적습니다.
- 최신 `develop`에서 작업 브랜치를 생성합니다. 브랜치 이름은 소문자와 하이픈을 사용합니다.
  - 예: `feat/12-login-api`, `fix/13-photo-upload`, `docs/20-update-docs`
- `develop`은 개발 통합 브랜치, `main`은 EC2 운영 배포용 브랜치입니다.

## 커밋 규칙

한국어로 작업 내용을 쓰고, 이슈 번호와 소문자 타입을 앞에 붙입니다.

```text
[#12] feat : 로그인 API 구현
```

주요 타입: `feat`, `fix`, `refactor`, `docs`, `chore`, `test`

## 코드 및 보안 규칙

- Java 클래스는 `PascalCase`, 메서드와 변수는 `camelCase`로 작성합니다.
- 기능 도메인 안에 `controller`, `service`, `repository`, `dto`, `entity`를 둡니다.
  - HTTP 요청/응답 매핑은 `controller`, 요청·응답 모델은 `dto`, 비즈니스 규칙은 `service`, 데이터 접근은 `repository`에서 담당합니다.
- API 요청/응답 스펙이나 에러 코드를 변경하면 Swagger 어노테이션과 팀 문서(`docs/`)를 함께 갱신하고 프론트엔드에 공유합니다.
- **시크릿 및 AWS 자격증명 금지**: `JWT_SECRET`, DB 비밀번호, 카카오 키, AWS Access Key / Secret Key는 절대 코드나 커밋에 포함하지 않습니다.
- **프로필 분리 준수**: AWS S3·Rekognition 연동 코드는 EC2 IAM Role 기반(`mysql` 프로필)으로 동작하며, 로컬 PC에서는 `local` 프로필(H2 + Mock)로 서버 기동 및 테스트가 가능하도록 유지합니다.

## PR 및 배포 규칙

### 기능 개발 PR (`작업 브랜치` → `develop`)

- PR 본문에 관련 이슈 번호(`Closes #번호`), 변경 내용, 로컬 실행 및 테스트 검증 결과를 적습니다.
- 팀원 1명 이상의 승인 후 병합합니다.

### 운영 배포 PR (`develop` → `main`)

- 배포 시 `develop`에서 `main`으로 PR을 올리며, EC2 배포 확인을 위해 승인 없이 셀프 병합할 수 있습니다.
- **병합 방식**: 브랜치 이력 충돌을 막기 위해 반드시 **Merge commit**으로 병합합니다(Squash merge 금지).
- **배포 전 확인**:
  1. 새로 추가된 환경변수가 EC2 서버에 등록되어 있는지 확인합니다.
  2. 엔티티 제약조건(`UNIQUE`, `NOT NULL` 등) 변경 시 기존 RDS 데이터와 충돌하지 않는지 확인합니다(배포 실패 시 JAR는 롤백되지만 DB 변경은 되돌려지지 않습니다).
- **배포 후 확인**: GitHub Actions `Deploy to EC2` 성공 여부와 외부 `/health`, `/swagger-ui/index.html` 응답을 확인합니다.
