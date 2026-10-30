# 시나리오 환경 인수인계 (2026-10-30)

| 담당 | AWS IAM 사용자 | 웹 주소 | Session Manager EC2 |
|---|---|---|---|
| A | `soome` | https://d3udt1wwneki7g.cloudfront.net | `i-0603d9f4b915d0671` |
| B | `siyeon` | https://d2p5hvca2kz176.cloudfront.net | `i-0bc547d82f2ed79cd` |
| C | `tthungjun` | https://d17lrmksf4bmr.cloudfront.net | `i-066224758c002a395` |

각자 AWS 콘솔에서 위 EC2를 선택하고 연결 → Session Manager로 접속한다. 서버의 AWS 역할은 각자 `capstone-gallery-research-a-backend`, `-b-backend`, `-c-backend`다. 개인 액세스 키를 컨테이너에 넣지 않는다.

각 담당자가 자기 환경의 사이트에서 실험 계정을 직접 회원가입하고 이메일 인증 후 로그인한다. 계정 비밀번호는 담당자가 관리한다. 초기 검증 때 자동 생성했던 합성 계정 9개·사진 9장·폴더 항목 9개와 그 S3 버전/삭제 마커 15개는 사용자 요청으로 삭제했고, 로컬 비밀번호 파일 4개도 제거했다. 서버·버킷·테이블·사용자 풀은 유지했다.

## 확인 결과

- 각 API `/health`가 `200 {"status":"UP"}`를 반환했다.
- EC2 3대가 Session Manager `Online`이다.
- 환경별 28건, 총 84건의 CORS·웹·SRP 로그인·폴더 초기화·사진 업로드/목록/상세/다운로드/공개 범위 변경/삭제·객체 인가·교차 사용자 풀 토큰 차단 점검을 통과했다.
- 검증 당시 환경마다 비공개 사진 2장과 이용자 공개 사진 1장을 사용했다. 이 합성 데이터는 검증 후 삭제했으므로 담당자가 새 실험 데이터를 준비한다.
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

## 실험 데이터 준비

각 담당자가 직접 계정과 사진을 준비하고 기준 상태를 기록한다. 아래 기능 점검 JSON에 남은 사진 ID와 해시는 과거 검증 기록이며 현재 사용 가능한 사진 목록이 아니다. 삭제한 합성 계정의 비밀번호 파일은 더 이상 존재하지 않는다.

검증 당시 메타데이터·S3 버전 목록과 삭제 결과는 로컬 실험 기록으로 보관하며, 감사 로그와 PITR 보관 이력은 유지한다. 새 담당자 데이터나 기존 대조 사이트의 데이터는 삭제 대상에 포함하지 않았다.

[구성·재배포·실험 경계](../research-scenario-isolation.md)를 참고한다.
