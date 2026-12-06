# Terraform 실행 및 상태 관리

공동 사진첩 프로젝트의 AWS 인프라를 Terraform으로 관리한다.
Terraform 상태는 전용 S3 버킷에 저장하고, S3 잠금 파일로 동시 변경을 방지한다.

이슈 #30 연구 시나리오용 격리 환경, DynamoDB 감사·복구 준비는
[`docs/research-lab-operations.md`](../../docs/research-lab-operations.md)를 따른다.
개발 환경과 다른 `gallery/research/terraform.tfstate` 키를 사용하고,
실제 AWS 적용 전 연구 환경 계획을 검토한다.

## 1. 필요한 도구 및 버전

| 도구 | 버전 기준 |
|---|---|
| Terraform | 프로젝트 설정 기준 `>= 1.10.0, < 2.0.0` |
| AWS CLI | v2 |
| AWS Provider | 현재 초기화 출력 기준 `6.66.0` |

로컬 도구 버전 확인:

```bash
terraform version
aws --version
```

- 최초 작업자의 Terraform 버전: 'v1.16.3'
- 최초 작업자의 AWS CLI 버전: `2.36.50`
- 팀원은 가능한 한 같은 Terraform 버전을 사용한다.
- AWS Provider의 선택 버전은 `.terraform.lock.hcl`로 공유한다.
- `.terraform.lock.hcl`은 Git에 커밋한다.
- Provider 업그레이드는 팀원과 합의한 후 진행한다.

## 2. AWS 프로필 설정

현재 로컬 개발 환경은 IAM 사용자 액세스 키를 사용하는
`capstone-iam` 프로필을 기준으로 한다.

### 최초 설정

```bash
aws configure --profile capstone-iam
```

입력 항목:

| 항목 | 입력값 |
|---|---|
| AWS Access Key ID | 본인 IAM 사용자의 Access Key |
| AWS Secret Access Key | 해당 Secret Key |
| Default region name | `ap-northeast-2` |
| Default output format | `json` |

자격증명은 각자 로컬에 설정한다.
팀원의 키를 공유하거나 코드·README·GitHub에 기록하지 않는다.

### 작업 시작 시

```bash
export AWS_PROFILE=capstone-iam
aws sts get-caller-identity
```

출력된 `Account`와 `Arn`을 확인하여 프로젝트 AWS 계정과
의도한 IAM 사용자로 인증되었는지 확인한다.

`export` 설정은 현재 터미널 세션에 적용된다.
새 터미널에서는 다시 설정한다.

MFA가 필요한 계정 정책을 사용하는 경우,
MFA 인증을 거친 임시 자격증명 프로필을 사용한다.

## 3. Terraform 상태 저장소

사진 저장용 버킷과 별개의 S3 버킷에 Terraform 상태를 저장한다.

| 항목 | 설정 |
|---|---|
| 버킷 이름 | capde26-tstate-1 |
| 리전 | `ap-northeast-2` |
| 상태 객체 키 | `gallery/dev/terraform.tfstate` |
| 잠금 객체 키 | `gallery/dev/terraform.tfstate.tflock` |
| 퍼블릭 액세스 | 모두 차단 |
| 객체 소유권 | ACL 비활성화 |
| 버전 관리 | 활성화 |
| 기본 암호화 | SSE-S3 |
| 상태 잠금 | `use_lockfile = true` |

버전 관리는 상태 파일의 이전 버전을 보관하여 복구에 활용한다.
상태 파일에는 민감한 정보가 포함될 수 있으므로 접근 권한을 제한한다.

상태 버킷은 Terraform 백엔드 초기화 전에 존재해야 한다.
최초에 콘솔로 생성했다면 현재 애플리케이션 Terraform 코드로
관리되는 리소스가 아니라는 점을 유의한다.

## 4. 백엔드 설정

아래 명령은 모두 `infra/terraform`에서 실행한다.

### backend.tf

```hcl
terraform {
  backend "s3" {}
}
```

### backend.hcl.example

```hcl
bucket       = "REPLACE_WITH_STATE_BUCKET_NAME"
key          = "gallery/dev/terraform.tfstate"
region       = "ap-northeast-2"
encrypt      = true
use_lockfile = true
```

### 로컬 설정 파일 준비

최초 설정 시 예시 파일을 복사한다.

```bash
cp backend.hcl.example backend.hcl
```

`backend.hcl`의 `bucket`을 실제 상태 버킷 이름으로 변경한다.
이미 설정한 파일이 있다면 복사 명령으로 덮어쓰지 않는다.

팀원은 동일한 환경을 관리할 때 같은 버킷과 상태 객체 키를 사용한다.
AWS 자격증명은 이 파일에 넣지 않는다.

## 5. Terraform 실행 순서

### ① AWS 계정 확인

```bash
export AWS_PROFILE=capstone-iam
aws sts get-caller-identity
```

### ② 초기화

```bash
terraform init -backend-config=backend.hcl
```

S3 백엔드와 Provider를 준비한다.
최초 S3 연결 시 다음 메시지를 확인한다.

```text
Successfully configured the backend "s3"!
Terraform has been successfully initialized!
```

`Missing backend configuration` 경고가 나오면
현재 폴더에 저장된 `backend.tf`의 S3 선언을 확인한다.

기존 로컬 상태를 S3로 이전해야 하는 경우에는
대상 버킷을 확인한 후 다음 명령을 사용한다.

```bash
terraform init -migrate-state -backend-config=backend.hcl
```

기존 상태 파일을 임의로 삭제하지 않는다.

### ③ 코드 형식 및 구성 검증

```bash
terraform fmt -recursive
terraform validate
```

`validate` 성공은 코드 구성이 유효하다는 의미이며,
AWS 접근 권한과 실제 배포 성공까지 보장하지는 않는다.

### ④ 변경 계획 확인

```bash
terraform plan
```

생성·변경·삭제될 리소스를 확인한다.
의도하지 않은 삭제나 교체가 있으면 적용하지 않고 원인을 확인한다.

### ⑤ 변경 적용

```bash
terraform apply
```

명령이 표시하는 최종 계획을 확인하고 `yes`를 입력한다.

### ⑥ 적용 결과 확인

```bash
terraform state list
terraform plan
```

등록된 리소스를 확인하고, 추가 변경이 없다면
`No changes` 메시지를 확인한다.

## 6. 상태 저장소 접근 권한

기본 workspace에서 위 상태 경로를 사용하는 경우 필요한 권한은 다음과 같다.

| 대상 | 필요한 권한 |
|---|---|
| 상태 버킷 | `s3:ListBucket` |
| 상태 객체 | `s3:GetObject`, `s3:PutObject` |
| 잠금 객체 | `s3:GetObject`, `s3:PutObject`, `s3:DeleteObject` |

정책 예시의 `YOUR_STATE_BUCKET`을 실제 버킷 이름으로 변경한다.

```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Sid": "ListStatePrefix",
      "Effect": "Allow",
      "Action": "s3:ListBucket",
      "Resource": "arn:aws:s3:::YOUR_STATE_BUCKET",
      "Condition": {
        "StringLike": {
          "s3:prefix": [
            "gallery/dev/*"
          ]
        }
      }
    },
    {
      "Sid": "ReadWriteState",
      "Effect": "Allow",
      "Action": [
        "s3:GetObject",
        "s3:PutObject"
      ],
      "Resource": "arn:aws:s3:::YOUR_STATE_BUCKET/gallery/dev/terraform.tfstate"
    },
    {
      "Sid": "ManageStateLock",
      "Effect": "Allow",
      "Action": [
        "s3:GetObject",
        "s3:PutObject",
        "s3:DeleteObject"
      ],
      "Resource": "arn:aws:s3:::YOUR_STATE_BUCKET/gallery/dev/terraform.tfstate.tflock"
    }
  ]
}
```

위 정책은 상태 저장소 접근용이며, 버킷 최초 생성이나
EC2·VPC 등 서비스 리소스 생성 권한은 별도로 필요하다.

이 예시는 SSE-S3 및 기본 workspace 기준이다.
KMS 암호화나 다른 workspace를 도입하면 관련 권한을 조정한다.

## 7. 상태 저장 및 동시 잠금 검증

### 상태 저장 테스트

임시 파일 `state_check.tf`를 작성한다.

```hcl
resource "terraform_data" "state_check" {
  input = "capstone-state-check"
}
```

다음 명령으로 테스트 리소스만 추가되는지 확인하고 적용한다.

```bash
terraform plan
terraform apply
terraform state list
```

확인 항목:

- `terraform_data.state_check`가 상태 목록에 표시된다.
- S3에 `gallery/dev/terraform.tfstate`가 저장된다.
- 다시 `terraform plan`을 실행하면 추가 변경이 없다.

`terraform_data` 자체는 EC2 등 AWS 서비스 리소스를 생성하지 않는다.
S3 상태 저장과 요청에는 해당 서비스 요금이 적용될 수 있다.

### 동시 잠금 테스트

1. 테스트 리소스의 `input` 값을 다른 문자열로 변경한다.
2. 첫 번째 터미널에서 `terraform apply`를 실행한다.
3. 승인 질문에서 입력하지 않고 대기한다.
4. 두 번째 터미널에서 같은 폴더와 AWS 프로필로 실행한다.

```bash
export AWS_PROFILE=capstone-iam
terraform plan -lock-timeout=5s
```

5. 두 번째 작업이 상태 잠금 획득 실패로 중단되는지 확인한다.
6. 첫 번째 터미널에 `no`를 입력해 작업을 취소한다.

잠금을 우회하는 `-lock=false`는 사용하지 않는다.
다른 작업이 실행 중인 상태에서 잠금 파일을 수동으로 삭제하지 않는다.

### 테스트 정리

`state_check.tf`를 삭제한 뒤 `terraform apply`를 실행한다.
테스트 리소스만 삭제되는지 확인하고 승인한다.

### 검증 결과

아래 결과는 실제 실행 후 기록한다.

| 검증 항목 | 기대 결과 | 실제 결과 |
|---|---|---|
| S3 백엔드 초기화 | 경고 없이 연결 성공 | 확인 |
| 상태 저장 | S3에 상태 객체 생성 | 확인 |
| 상태 조회 | 테스트 리소스 표시 | 확인 |
| 재실행 | 추가 변경 없음 | 확인 |
| 동시 작업 | 두 번째 작업의 잠금 획득 실패 | 확인 |
| 잠금 해제 | 첫 작업 취소 후 정상 작업 가능 | 확인 |
| 테스트 정리 | 테스트 리소스만 상태에서 제거 | 확인 |

- 검증 일시: 26.9.23 16:50
- 검증자: 하성준
- 관련 PR 또는 증적: issue5

## 8. Git 관리 및 상태 버킷 보존

### Git에 포함하는 파일

- Terraform 코드인 `*.tf`
- `.terraform.lock.hcl`
- `backend.hcl.example`
- README 및 비밀값 없는 설정 예시

### Git에서 제외하는 파일

```gitignore
**/.terraform/*
*.tfstate
*.tfstate.*
*.tfplan
backend.hcl
.env
.env.*
!.env.example
*.tfvars
*.tfvars.json
!*.tfvars.example
```

`.gitignore`는 이미 추적 중인 파일을 자동으로 제거하지 않는다.
커밋 전 변경 목록을 확인한다.

### 상태 버킷 보존 원칙

- 실험용 EC2·VPC 등을 정리할 때 상태 버킷은 삭제하지 않는다.
- 상태 객체와 이전 버전을 임의로 삭제하지 않는다.
- 상태 버킷은 일반 실험 리소스의 일괄 삭제 대상에서 제외한다.
- 프로젝트 종료 시에도 관리 중인 리소스와 상태 보관 필요성을
  확인한 후 별도로 정리한다.
