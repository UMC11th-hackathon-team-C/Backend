# EC2 자동 배포

## PR 자동 검증(CI)

`develop` 또는 `main` 대상 PR 생성·추가 커밋·재오픈·Draft 해제 시 `PR CI`가 실행됩니다. 기본 checkout으로 PR과 대상 브랜치를 합친 커밋을 검사하며 Java 17에서 `./mvnw -B -ntp clean verify`로 컴파일·테스트·JAR 패키징을 확인합니다.

CI는 `local` 프로필과 AWS 비활성화 설정을 사용합니다. 실제 AWS·RDS·EC2에 접속하지 않으며 GitHub Secrets 추가 등록도 필요하지 않습니다. 테스트용 DB·토큰 설정과 카카오 대체 서버는 테스트 코드가 제공합니다.

PR의 Checks → `Build and test (Java 17)` 결과를 확인하세요. 테스트 보고서는 Actions 실행의 Artifacts에서 내려받을 수 있고 7일간 보관합니다. 같은 PR에 새 커밋이 올라오면 이전 CI만 취소하며 EC2 배포 작업에는 영향을 주지 않습니다.

CI 등록만으로 실패한 PR의 병합이 자동 차단되지는 않습니다. 필수 검사로 강제하려면 첫 실행 후 룰셋의 Required status checks에 해당 검사를 별도로 등록해야 합니다. 이 변경에서는 기존 룰셋과 CD를 수정하지 않습니다.

## main 자동 배포(CD)

`main`에 변경이 반영되면 Java 17로 Maven 빌드 후 EC2에 JAR를 전송합니다. `muldeum.service`를 재시작하고 헬스 체크에 실패하면 이전 JAR로 복구합니다. 배포 실행은 순차 처리하며, 재시작 중 짧은 중단이 발생합니다.

## 서버 전제

- SSH 사용자 `ubuntu`, Java 17, 실행 파일 `/home/ubuntu/app.jar`
- 실행 중인 `muldeum.service`와 비밀번호 입력 없이 사용하는 sudo 권한
- `curl`, `flock`, `sha256sum` 명령 사용 가능
- 서비스의 프로필과 DB 환경변수는 EC2에서 관리

## GitHub Secrets

Backend의 Settings → Secrets and variables → Actions에서 등록합니다.

| 이름 | 값 |
| --- | --- |
| EC2_HOST | EC2 공인 IP 또는 도메인 |
| EC2_USER | ubuntu |
| EC2_SSH_KEY | 접속용 PEM 개인키 전체 |
| EC2_KNOWN_HOSTS | 아래 방식으로 확인한 SSH 서버 공개키 행 |

EC2에 이미 접속한 터미널에서 실행하고, 출력된 한 줄을 EC2_KNOWN_HOSTS에 넣습니다. IP가 변경되면 다시 갱신합니다.

```bash
printf '3.80.122.35 '
cat /etc/ssh/ssh_host_ed25519_key.pub
```

개인키는 채팅이나 레포에 올리지 않고 Secrets에만 등록합니다. GitHub 실행 환경에서 EC2의 SSH 포트에 접속할 수 있어야 합니다.

## 실행 확인

PR을 develop에 합친 뒤 develop → main PR을 머지하면 자동 실행됩니다. 워크플로가 main에 반영된 후에는 Actions → Deploy to EC2 → Run workflow에서 main을 선택해 재실행할 수도 있습니다.

빌드, SSH, 업로드, 서비스 재시작 단계의 성공 여부는 Actions 로그에서 확인합니다. 성공 후 외부 /health 및 Swagger에도 접속해 확인합니다.

RDS를 사용하려면 서비스에 mysql 프로필과 DB 환경변수를 설정합니다. 기본 local 프로필은 H2 인메모리 DB를 사용하므로 앱 재시작 시 데이터가 사라집니다. JAR 복구는 데이터베이스 변경을 되돌리지 않습니다.


## CloudFront HTTPS 접속

- API Base URL: `https://d7gtcp2pfwlq5.cloudfront.net`
- Swagger: `https://d7gtcp2pfwlq5.cloudfront.net/swagger-ui/index.html`
- 원본: EC2 퍼블릭 DNS, HTTP 8080, 원본 경로 없음
- 뷰어: HTTPS only, HTTP 메서드 7개 모두 허용
- 캐시 정책: CachingDisabled
- 원본 요청 정책: AllViewerExceptHostHeader (인증 헤더·쿼리·쿠키 전달)

Swagger의 OpenAPI 서버 URL은 `/`입니다. 브라우저가 Swagger를 연 주소를 기준으로 API를 호출하므로 CloudFront에서는 HTTPS 주소를, 로컬에서는 localhost 주소를 사용합니다. EC2의 내부 HTTP 원본 주소를 문서 실행 대상으로 자동 생성하지 않습니다. 별도 환경변수나 전달 헤더 신뢰 설정은 필요하지 않습니다.

배포 후 `/v3/api-docs`의 `servers[0].url`이 `/`인지 확인하고, Swagger에서 로그인 → Authorize → `/api/users/me` 호출을 확인합니다. 프론트의 Base URL에는 CloudFront HTTPS 주소를 사용합니다. Flutter 웹은 별도로 서버 CORS 허용 출처 확인이 필요합니다.

현재 앱과 CloudFront 사이는 HTTPS이고 CloudFront와 EC2 사이는 HTTP입니다. EC2 8080은 원본 접속에 필요하므로 무조건 차단하거나 localhost로만 바인딩하면 안 됩니다. 추후 원본 접근 제한·구간 암호화는 별도 검토합니다. EC2 공인 주소가 바뀌면 CloudFront 원본 DNS와 CD 접속 설정도 갱신합니다.


## 회원탈퇴 배포 준비

카카오 회원의 탈퇴에는 서버 전용 `KAKAO_ADMIN_KEY`가 추가로 필요합니다. 같은 앱의 키를 EC2 서비스 환경에 설정하고 재시작하세요. 키는 프론트에 전달하지 않습니다. 미설정 시 카카오 탈퇴는 USER503으로 거절되며 로컬 회원 탈퇴는 사용 가능합니다. `users.withdrawal_requested` 컬럼 추가 및 60초 간격의 실패 정리 재처리를 포함합니다. 배포 후 전용 계정으로만 테스트하고 기존 팀 테스트 계정은 임의로 삭제하지 않습니다. [회원탈퇴 API 및 운영 주의](withdrawal-api.md)를 참고하세요.


## 리프레시 토큰 배포

`REFRESH_TOKEN_TTL_SECONDS`는 선택 설정이며 기본 14일입니다. `users.refresh_token_expires_at` 컬럼 추가를 확인하세요. 기존 refresh_token 컬럼에는 해시만 저장하며 추가 JWT 비밀키는 필요 없습니다. 로그인 유지 기능을 처음 적용한 앱은 새 로그인으로 두 토큰을 받아 저장해야 합니다. [갱신 API 및 구민 전달사항](refresh-token-api.md)을 참고하세요.
