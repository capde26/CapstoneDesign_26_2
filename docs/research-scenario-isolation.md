# A/B/C 병행 실험 환경

기존 `dev`와 정상 동작 대조용 `research`를 보존하고 `research-a`, `research-b`, `research-c` 워크로드를 추가한다. 담당자가 바꾸는 컨테이너·IMDS·역할·사진·메타데이터·API 인증 설정은 각 실험 환경에 배정한다.

## 구성과 권한

| 시나리오 | 담당 IAM 사용자 | 전용 자원 | 실험용 추가 권한 |
|---|---|---|---|
| A: 컨테이너·IMDS·IAM | `soome` | EC2, 역할, 보안 그룹, 버킷, 테이블 2개, API, 사용자 풀, 웹 | 자기 EC2의 IMDS 옵션 변경 |
| B: SSE-C | `siyeon` | EC2, 역할, 보안 그룹, 버킷, 테이블 2개, API, 사용자 풀, 웹 | 자기 사진 버킷의 암호화 설정 변경 |
| C: 인증·객체 인가 | `tthungjun` | EC2, 역할, 보안 그룹, 버킷, 테이블 2개, API, 사용자 풀, 웹 | 자기 HTTP API의 라우트·Authorizer 설정 변경 |

각 EC2 역할은 자기 사진 버킷·테이블만 읽고 수정할 수 있다. EC2 간 직접 앱 포트 접근을 허용하지 않으며, 앱 포트는 공통 ALB 보안 그룹에서만 접근한다. 퍼블릭 IP나 SSH 포트를 열지 않고 Session Manager로 접속한다. 기본 IMDS는 v2 필수, hop limit 2이며 SSE-C는 세 버킷 모두 기본 차단이다.

VPC·서브넷·NAT·Gateway Endpoint·ALB·VPC Link·ECR·감사 저장소와 Stream 보관 Lambda는 공유한다. ALB는 전용 리스너 8081(A), 8082(B), 8083(C)를 추가하며 기존 80번 리스너를 보존한다. 공통 감사는 세 환경의 S3/DynamoDB 데이터 이벤트와 Streams 변경 전후 이미지를 함께 수집하고, 자원 이름으로 시나리오를 구분한다.

담당자 그룹은 인라인 정책을 사용한다. 기존 계정의 관리형 정책 연결 개수를 추가로 소비하지 않는다. `tthungjun`에는 세 프론트 배포와 세 EC2의 SSM 배포 명령을 위한 coordinator 그룹도 연결한다. 이 그룹은 신규 환경에만 적용한다. 기존 사용자 정책은 유지하므로, 기존 정책이 더 넓은 권한을 주고 있다면 새 그룹의 Allow 정책이 그 권한을 제한하지 않는다. 같은 AWS 계정의 관리자와 공통 네트워크 장애까지 격리하는 구성은 아니다.

## 적용과 상태 관리

빠른 구축을 위해 현재 research 상태 `gallery/research/terraform.tfstate` 안의 `module.research_scenarios["a"|"b"|"c"]`로 관리한다. 상태 이동이나 기존 자원 재생성은 하지 않는다. Terraform 적용은 coordinator 한 명이 순서대로 수행하고, 담당자의 실험은 서로 다른 대상에서 병행한다. **세 명이 같은 상태에 동시에 apply하지 않는다.**

최초 적용 계획은 생성 165개, 공통 감사 설정 변경 2개, 삭제·교체 0개다. 적용 중 coordinator의 로그 생성 권한 보완용 그룹 인라인 정책 1개를 추가했다. HTTP API 본체에는 프로젝트 태그를 유지하며, 스테이지는 자동 태깅 의존성이 없는 별도 provider로 관리한다. 추가 EC2 `t3.small` 3대와 암호화 gp3 디스크 총 60GB가 상시 비용을 만들며, S3·CloudFront·HTTP API·로그·PITR·데이터 이벤트는 사용량에 따라 추가 비용이 생긴다. NAT와 ALB를 새로 생성하지 않는다. [EC2 요금](https://aws.amazon.com/ec2/pricing/on-demand/), [EBS 요금](https://aws.amazon.com/ebs/pricing/)

연구 상태로 초기화한 별도 checkout의 `infra/terraform`에서 실행한다.

```bash
cp research-scenarios.tfvars.example research-scenarios.tfvars
terraform init -backend-config=backend-research.hcl
terraform plan -var-file=research-lab.tfvars -var-file=research-scenarios.tfvars -out=scenarios.tfplan
terraform apply scenarios.tfplan
terraform output -json research_scenarios
```

최초 적용 뒤에도 `enable_research_scenarios=true`와 이미지 값을 연구 변수 파일에 유지한다. 이 값을 누락하거나 false로 바꾸면 세 실험 모듈이 삭제 대상으로 계획될 수 있다. 현재 작업자의 원래 `capstone-research-lab/infra/terraform/research-lab.tfvars`에도 설정을 보존했다. `dev` 상태에서는 이 기능을 켜지 않는다.

## 웹 배포와 테스트 계정

프론트 의존성을 준비한 뒤 coordinator AWS 프로필로 실행한다. 스크립트는 Terraform 출력의 각 API·사용자 풀·클라이언트를 주입하고 세 프론트를 각각 빌드해 자기 버킷에 게시한다. 기존 프론트 설정 파일은 실행 뒤 복원한다.

```bash
cd frontend
npm ci
cd ..
AWS_PROFILE=capstone-iam node scripts/publish-scenario-frontends.mjs
```

환경별로 `attacker`, `owner`, `control` 역할의 합성 테스트 계정을 생성해 제공한다. 실제 개인 이메일을 사용하거나 안내 메일을 발송하지 않는다. 비밀번호·토큰·전체 Presigned URL은 저장소와 일반 로그에 넣지 않는다. 계정 비밀번호 파일은 로컬 전용 경로에 권한 0600으로 보관한다.

테스트 계정 준비와 정상 경로 점검 도구는 다음과 같다. 마지막 점검은 합성 사진만 생성·수정·삭제하고, 환경별 비공개 사진 2장과 이용자 공개 사진 1장을 기준 데이터로 남긴다. 결과에는 사진 ID·해시·판정만 기록하며 토큰과 URL은 메모리에서만 사용한다.

```bash
terraform -chdir=infra/terraform output -json research_scenarios > /SAFE_LOCAL_PATH/scenario-targets.json
AWS_PROFILE=capstone-iam python3 scripts/prepare-scenario-users.py /SAFE_LOCAL_PATH/scenario-targets.json /SAFE_LOCAL_PATH/scenario-test-accounts.json
node frontend/scripts/scenario-smoke.mjs /SAFE_LOCAL_PATH/scenario-targets.json /SAFE_LOCAL_PATH/scenario-test-accounts.json /SAFE_LOCAL_PATH/recovery-test.jpg /SAFE_LOCAL_PATH/scenario-baseline-results.json
```

## 팀원 시작 절차

1. 자기 환경의 웹 주소와 테스트 계정으로 로그인한다. 각 환경의 사용자 풀이 달라 대조용 research 계정을 재사용하지 않는다.
2. AWS에서는 자기 IAM 사용자로 로그인하고, 할당된 EC2에만 Session Manager로 접속한다.
3. 호스트에서 `aws sts get-caller-identity`를 실행해 `research-a-backend`, `research-b-backend`, `research-c-backend` 중 자기 역할인지 확인한다.
4. `sudo docker ps`와 `sudo docker inspect capstone-backend`로 컨테이너를 확인한다. AWS 키를 환경 파일에 넣지 않는다.
5. 실험 전 자원 이름, 테스트 사진 ID, 공개 범위, 파일 해시, 변경할 설정과 원복 절차를 기록한다.

A는 자기 EC2의 컨테이너·IMDS 옵션과 자기 역할이 가진 데이터 접근 범위를 비교한다. B는 자기 사진 버킷에서 SSE-C 차단/허용을 비교하고 키와 원본 버전을 보관한다. C는 자기 API/컨테이너에서 인증 누락과 객체 인가 누락을 분리해 비교한다. 기본 환경은 정상 인증·인가가 적용된 상태이며 취약 조건은 담당 실험에서 명시적으로 적용한다.

B의 Terraform 제어 값은 `scenario_b_allow_sse_c`다. 콘솔에서 직접 암호화 설정을 변경했다면 다음 적용 시 차이를 확인한다. A의 실행 중 EC2 IMDS 변경은 launch template과 별개이므로 원복 시 실제 인스턴스에 v2 필수/hop limit 2를 다시 적용한다. C의 컨테이너 코드를 바꿨다면 기준 ECR 이미지로 다시 실행해야 하며, Terraform apply만으로 컨테이너 내부 코드가 복원되지는 않는다.

복합 시나리오는 개별 실험의 기준 상태를 복구한 뒤 별도 조율된 실행으로 진행한다. 독립 실험 중 A 역할에 B/C 버킷·테이블 권한을 추가하지 않는다. 연쇄 실험은 합의한 한 실험 대상 안에서 임시 권한을 구성하고 종료 후 제거한다.

실제 접속 주소와 완료된 점검 결과는 [시나리오 환경 인수인계](results/scenario-environments-20261030.md)에 기록했다.

coordinator 로그 생성 권한은 모듈보다 먼저 적용되도록 의존성을 지정했다. 실행 중 EC2의 user-data는 launch template 값과 명시적으로 일치시켜 후속 apply가 초기화 스크립트를 지우거나 호스트를 재시작하지 않도록 했다.
