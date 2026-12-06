# 개발 환경 네트워크 구성

## 구성 목적

공동 사진첩 서비스의 API Gateway와 백엔드를 연결할 네트워크 기반을 구성한다.
이번 작업에서는 VPC, 서브넷, 라우팅, Gateway Endpoint 및 보안 그룹을 생성한다.

API Gateway, VPC Link, 내부 ALB, EC2는 후속 이슈에서 생성하고 연결한다.

## 네트워크 구성

| 항목 | 설정 |
|---|---|
| 리전 | ap-northeast-2 |
| VPC CIDR | 10.20.0.0/16 |
| 사용 AZ | ap-northeast-2a, ap-northeast-2c |
| 퍼블릭 서브넷 A | 10.20.1.0/24 |
| 퍼블릭 서브넷 C | 10.20.2.0/24 |
| 프라이빗 서브넷 A | 10.20.11.0/24 |
| 프라이빗 서브넷 C | 10.20.12.0/24 |
| Internet Gateway | VPC에 연결 |
| NAT Gateway | 퍼블릭 서브넷 A에 1개 배치 |
| Gateway Endpoint | S3, DynamoDB |
| 엔드포인트 연결 대상 | 두 프라이빗 라우팅 테이블 |

## 라우팅

| 출발 위치 | 목적지 | 경로 |
|---|---|---|
| 퍼블릭 서브넷 | 0.0.0.0/0 | Internet Gateway |
| 프라이빗 서브넷 | 0.0.0.0/0 | NAT Gateway |
| 프라이빗 서브넷 | 동일 리전 S3의 대상 IPv4 주소 | S3 Gateway Endpoint |
| 프라이빗 서브넷 | 동일 리전 DynamoDB의 대상 IPv4 주소 | DynamoDB Gateway Endpoint |
| VPC 내부 | VPC CIDR | local |

S3와 DynamoDB의 엔드포인트 경로는 서비스의 관리형 Prefix List를 사용한다.
대상 주소가 일치하는 트래픽은 NAT Gateway 대신 Gateway Endpoint를 사용한다.

## 서비스별 보안 그룹

| 보안 그룹 | 인바운드 허용 | 아웃바운드 허용 |
|---|---|---|
| VPC Link SG | 없음 | ALB SG 대상 TCP 80 |
| ALB SG | VPC Link SG에서 TCP 80 | Backend SG 대상 TCP 8080 |
| Backend SG | ALB SG에서 TCP 8080 | 전체 IPv4 대상 TCP 443 |

보안 그룹은 연결의 응답 트래픽을 자동으로 허용한다.
S3·DynamoDB Gateway Endpoint에는 보안 그룹을 연결하지 않는다.

## 허용·차단 정책

아래 정책은 후속 이슈에서 각 리소스에 해당 보안 그룹을 연결했을 때의 설계 기준이다.
추가 보안 그룹의 규칙으로 접근 범위가 넓어지지 않도록 확인한다.

| 통신 경로 | 정책 | 용도 또는 사유 |
|---|---|---|
| VPC Link → 내부 ALB:80 | 허용 | API 요청 전달 |
| 내부 ALB → EC2:8080 | 허용 | 백엔드 요청 및 동일 포트의 상태 확인 |
| EC2 → 외부:443 | 허용 | AWS API 및 HTTPS 이미지 다운로드 |
| ALB SG 이외의 출발지 → EC2:8080 | 허용 규칙 없음 | 백엔드 직접 접근 제한 |
| 외부 → EC2:22 | 허용 규칙 없음 | SSH 접근 미사용 |
| EC2 → 외부:80 | 허용 규칙 없음 | HTTP 아웃바운드 미허용 |

EC2의 TCP 443 아웃바운드는 목적지 전체를 허용하는 초기 개발 설정이다.
S3와 DynamoDB에 대한 실제 데이터 접근 권한은 IAM 및 리소스 정책에서 별도로 제어한다.

## 설계상 고려사항

- NAT Gateway 1개를 두 AZ가 공유한다.
- NAT Gateway가 위치한 AZ에 장애가 발생하면 양쪽 프라이빗 서브넷의 NAT 경유 통신이 영향을 받는다.
- 다른 AZ에서 NAT Gateway를 이용하면 AZ 간 데이터 전송 비용이 발생할 수 있다.
- NAT Gateway와 퍼블릭 IPv4에는 유지 비용이 발생한다.
- 현재 내부 통신은 ALB 80, 백엔드 8080을 기준으로 한다.
- 백엔드 포트와 상태 확인 포트는 실제 애플리케이션 설정과 일치시킨다.
- Gateway Endpoint 정책은 현재 기본 정책이며, 앱 리소스와 IAM 역할 확정 후 접근 범위를 검토한다.
- 정상 서비스용 네트워크를 구성하며, 취약 설정 실험은 별도 이슈에서 진행한다.

## 검증 결과

직접 확인한 항목만 완료로 변경한다.

- [v] terraform validate 통과
- [v] terraform plan에서 No changes 확인
- [v] 두 퍼블릭 서브넷의 라우팅 테이블 연결 확인
- [v] 두 프라이빗 서브넷의 라우팅 테이블 연결 확인
- [v] 퍼블릭 기본 경로가 Internet Gateway를 가리키는지 확인
- [v] 프라이빗 기본 경로가 NAT Gateway를 가리키는지 확인
- [v] 두 프라이빗 라우팅 테이블에 S3·DynamoDB 엔드포인트 경로 확인
- [v] 보안 그룹 3개와 규칙 확인
- [v] 후속 작업에 필요한 Terraform 출력값 확인

실제 API Gateway → ALB → EC2 통신과 EC2의 외부·엔드포인트 통신은
관련 리소스를 생성하고 연결한 후 검증한다.