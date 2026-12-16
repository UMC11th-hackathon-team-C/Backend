# 물듦 백엔드 협업 가이드

## 브랜치와 이슈

- 작업 전에 GitHub 이슈를 만들고 완료 조건을 적습니다.
- 최신 `develop`에서 작업 브랜치를 만듭니다. 브랜치 이름에는 소문자와 하이픈을 사용합니다. 예시는 `feat/12-login-api`와 `fix/13-photo-upload`입니다.
- `develop`은 개발 통합 브랜치, `main`은 EC2 배포용 브랜치입니다.

## 커밋

한국어로 작업 내용을 쓰고, 이슈 번호와 소문자 타입을 앞에 붙입니다.

```text
[#12] feat : 로그인 API 구현
```

## 코드

- Java 클래스는 PascalCase, 메서드와 변수는 camelCase로 작성합니다.
- 기능 도메인 안에 `controller`, `service`, `repository`, `dto`를 둡니다. HTTP 처리는 `controller`, 요청·응답 모델은 `dto`, 서비스 규칙은 `service`, 데이터 접근은 `repository`에서 담당합니다.
- API 동작을 변경하면 Swagger 응답과 팀 API 명세를 함께 확인합니다.

## PR

- 작업 브랜치에서 `develop`을 대상으로 PR을 올리고, 본문에 이슈 번호와 변경 내용, 실행 및 검증 결과를 적습니다.
- 두 보호 브랜치에 병합하려면 팀원 한 명의 승인이 필요합니다. 배포할 때는 `develop`에서 `main`으로 PR을 올립니다.
