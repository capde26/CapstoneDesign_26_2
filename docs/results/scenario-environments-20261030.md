# 시나리오 환경 인수인계 (2026-10-30)

| 담당 | AWS IAM 사용자 | 웹 주소 | Session Manager EC2 |
|---|---|---|---|
| A | `soome` | https://d3udt1wwneki7g.cloudfront.net | `i-0603d9f4b915d0671` |
| B | `siyeon` | https://d2p5hvca2kz176.cloudfront.net | `i-0bc547d82f2ed79cd` |
| C | `tthungjun` | https://d17lrmksf4bmr.cloudfront.net | `i-066224758c002a395` |

각자 AWS 콘솔에서 위 EC2를 선택하고 연결 → Session Manager로 접속한다. 서버의 AWS 역할은 각자 `capstone-gallery-research-a-backend`, `-b-backend`, `-c-backend`다. 개인 액세스 키를 컨테이너에 넣지 않는다.

환경별 Cognito 테스트 계정은 `attacker@research-a.example.com`, `owner@research-a.example.com`, `control@research-a.example.com` 형식이며 B/C는 주소의 `research-a`를 자기 환경으로 바꾼다. 각 계정의 비밀번호는 서로 다르고 로컬 전용 계정 파일에 보관한다. 비밀번호 파일은 저장소에 포함하지 않는다.

## 확인 결과

- 각 API `/health`가 `200 {"status":"UP"}`를 반환했다.
- EC2 3대가 Session Manager `Online`이다.
- 환경별 28건, 총 84건의 CORS·웹·SRP 로그인·폴더 초기화·사진 업로드/목록/상세/다운로드/공개 범위 변경/삭제·객체 인가·교차 사용자 풀 토큰 차단 점검을 통과했다.
- 환경마다 비공개 사진 2장과 이용자 공개 사진 1장이 기준 데이터로 남아 있다.
- 다운로드 파일의 SHA-256이 원본 단색 JPG와 일치했다.
- EC2 워크로드 역할의 S3 GetObject·DynamoDB UpdateItem에 대한 18개 IAM 시뮬레이션에서 자기 자원 허용·다른 실험 자원 거부를 확인했다.
- Stream 감사 연결 8개가 모두 `Enabled`/`OK`이고, 세 환경의 폴더·사진 테이블 6개 모두 S3 아카이브 적재를 확인했다.
- 공통 CloudTrail은 로깅 중이며 전달 오류가 없었다.
- 대조용 research API도 계속 `UP`이다.
- Terraform 최종 plan은 `No changes`다.

[공개 접속 설정](scenario-endpoints-20261030.json), [기능 점검과 기준 사진 ID/해시](scenario-baseline-results-20261030.json), [역할 권한 평가](scenario-isolation-results-20261030.json)를 참고한다.

## 각 실험 시작

A는 전용 EC2의 컨테이너 실행·IMDS·자기 역할의 데이터 접근 범위를 실험한다. B는 전용 사진 버킷에서 SSE-C 조건을 변경한다. C는 전용 API와 백엔드에서 인증 누락·객체 인가 누락을 분리해 실험한다. 초기 상태에는 정상 인증·인가와 SSE-C 차단이 적용되어 있다.

이 결과는 정상 기준 환경의 단일 준비 점검이다. 개별 취약 시나리오의 반복 실험이나 복합 피해 검증을 완료한 결과는 아니다. 담당자는 변경 조건·실행 시각·대상 사진 ID를 기록하고 자기 환경에서만 실험한다. 공동 네트워크와 Terraform 적용은 coordinator가 관리한다.

## 로컬 비밀정보와 복구 기준

작업자 로컬 `~/capstone-recovery-drill/scenario-a-accounts.json`(B/C도 각각 별도 파일)에 해당 환경의 계정만 담았다. 파일 권한은 0600이다. 담당자에게 자기 환경의 파일만 전달한다. 중앙 계정 목록이나 다른 담당자의 파일을 함께 전달하지 않는다.

초기 폴더·사진 메타데이터와 S3 버전 목록은 같은 로컬 디렉터리의 `scenario-baseline-snapshots/a|b|c/`에 보관했다. 토큰·임시 AWS 자격 증명·전체 Presigned URL은 기록하지 않았다.

[구성·재배포·실험 경계](../research-scenario-isolation.md)를 참고한다.
