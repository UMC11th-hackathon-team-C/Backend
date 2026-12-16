# 물듦 Backend
UMC 11th 해커톤 Team C 의 백엔드 저장소입니다.

## 앱 정보 (수정 예정)

- **앱 이름**: 물듦
- **패키지 이름**: `team_c_app`
- **Bundle ID / Application ID**: `com.umc.teamc.team_c_app`

## 팀원 소개

| 이름 | 담당 기능 |
| --- | --- |
| 진저 | SSO 로그인/회원가입, 마이페이지, 클라우드 인프라(AWS) |
|  환  | 카메라/색깔 API(핵심 기능) |

## 기술 스택

- Spring
- ?

## 프로젝트 구조 - 도메인 형식 예시

├─ auth/ - 진저's 도메인        
│  ├─ controller/
│  ├─ service/
│  └─ dto/
└─ photo/ - 환's 도메       
├─ controller/
├─ service/
└─ dto/

## 프로젝트 관련 문서

- [기능 명세서](https://app.notion.com/p/c11c3afd86d782d48c72014b8c4d3d03)
- [ERDCloud 데이터베이스 설계](https://www.erdcloud.com/d/WkvWM8oRPzqJAbeJJ)
- [프론트엔드 저장소](https://github.com/UMC11th-hackathon-team-C/Frontend)
 
## 브랜치 구조

- `main` : 제출 브랜치, EC2 배포용
- `develop` : 개발 브랜치, 사전 통합용

## 브랜치 운영 방식

- 작업을 이슈에 등록한 뒤, `develop`에서 작업 브랜치를 만들고, `develop`으로 PR을 올립니다.
- 팀원 한 명의 승인을 받은 이후에 Merge 합니다. 배포할 때는 `develop`에서 `main`으로 PR을 올립니다.
- PR의 경우 두 브랜치 모두 진저/환 서로의 승인이 필요합니다.
- (작업이 끝난 브랜치는 삭제)

### PR 관련 유의사항!

- PR 생성 전 `develop` 브랜치의 최신 내용을 반영합니다.
- PR 제목은 작업 내용을 명확하게 작성합니다.
- PR 본문에는 작업 내용 및 변경 사항을 작성합니다.
- 충돌(Conflict)이 없는 상태에서 Merge를 진행합니다.

## 커밋 메세지(참고용)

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

