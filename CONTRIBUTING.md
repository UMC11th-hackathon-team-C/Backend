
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
- **프로필 구분**: `local`은 H2, `mysql`은 MySQL 연결 설정입니다. 현재 미션·컬렉션·컬러 API는 두 프로필 모두 Mock이며, 프로필 변경만으로 실제 AWS 처리로 전환되지 않습니다. 실제 AWS 연동은 후속 구현하고 로컬 테스트가 가능하도록 유지합니다.
- **AWS 인증**: 실제 연동 구현 시 EC2에서는 SDK 기본 인증으로 기존 EC2 IAM Role을 사용합니다. 로컬 PC에서 AWS를 직접 호출하려면 별도로 승인된 개발자 인증을 사용하며, EC2 역할의 임시 자격증명을 복사해 공유하지 않습니다.

## PR 및 배포 규칙

### 기능 개발 PR (`작업 브랜치` → `develop`)

- PR 본문에 관련 이슈 번호(`Closes #번호`), 변경 내용, 로컬 실행 및 테스트 검증 결과를 적습니다.
- 팀원 1명 이상의 승인 후 병합합니다.
- PR의 `PR CI / Build and test (Java 17)` 결과를 확인하고 실패하면 수정 후 재검증합니다. 테스트 보고서는 해당 Actions 실행의 Artifacts에서 확인할 수 있습니다.

### 운영 배포 PR (`develop` → `main`)

- 배포 시 `develop`에서 `main`으로 PR을 올리며, EC2 배포 확인을 위해 승인 없이 셀프 병합할 수 있습니다.
- **병합 방식**: 브랜치 이력 충돌을 막기 위해 반드시 **Merge commit**으로 병합합니다(Squash merge 금지).
- **배포 전 확인**:
  1. 새로 추가된 환경변수가 EC2 서버에 등록되어 있는지 확인합니다.
  2. 엔티티 제약조건(`UNIQUE`, `NOT NULL` 등) 변경 시 기존 RDS 데이터와 충돌하지 않는지 확인합니다(배포 실패 시 JAR는 롤백되지만 DB 변경은 되돌려지지 않습니다).
- **배포 후 확인**: GitHub Actions `Deploy to EC2` 성공 여부와 외부 `/health`, `/swagger-ui/index.html` 응답을 확인합니다.
