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
