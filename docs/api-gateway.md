# API Gateway와 백엔드 연결

## 연결 구성

외부 HTTPS 요청 → HTTP API → VPC Link → 내부 ALB:80 → EC2:8080

- 리전: ap-northeast-2
- HTTP API ID: joj8q9j5ee
- 스테이지: $default
- 자동 배포: 활성화
- 라우트: GET /health
- 라우트 인증: NONE
- 통합 방식: HTTP_PROXY / VPC_LINK
- 통합 대상: 내부 ALB의 HTTP 리스너
- 경로 매핑: overwrite:path = $request.path

VPC Link와 내부 ALB는 사설 서브넷 A·C를 사용한다.

## 보안 그룹 연결

- VPC Link SG → ALB SG: TCP 80
- ALB SG → Backend SG: TCP 8080
- EC2 관리 접속: Session Manager

## ALB 상태 확인

- 대상 그룹: capstone-gallery-dev-tg
- 대상: i-0ebb1f1ed7e5d9e24
- 대상 포트: 8080
- 상태 확인 경로: /health
- 정상 응답 코드: 200

## 전체 연결 확인

맥의 infra/terraform에서 실행한다.

```bash
BACKEND_API_URL=$(terraform output -raw backend_api_endpoint)
curl -i "${BACKEND_API_URL}/health"
```

정상 결과:

- HTTP 200
- 응답 본문: {"status":"UP"}

## 통신 실패 시 확인 순서

1. API Gateway
   - $default 스테이지와 GET /health 라우트 확인
   - 라우트가 올바른 통합에 연결됐는지 확인
   - 백엔드 전달 경로가 /health인지 확인

2. VPC Link
   - 상태가 AVAILABLE인지 확인
   - 사설 서브넷과 VPC Link 보안 그룹 연결 확인

3. 내부 ALB
   - HTTP 80 리스너의 전달 대상 그룹 확인
   - 등록된 EC2:8080의 상태가 Healthy인지 확인
   - Unhealthy라면 대상의 상태 세부 정보 확인
   - VPC Link → ALB → EC2 보안 그룹 규칙 확인

4. EC2
   - Session Manager로 접속해 아래 명령 실행

```bash
sudo docker ps -a --filter name=capstone-backend
sudo docker logs --tail 80 capstone-backend
curl -i http://localhost:8080/health
```

## 배포 권한 관련 기록

Terraform 실행 사용자는 tthungjun이며 capstone-iam 프로파일을 사용한다.
API Gateway 배포 권한은 고객 관리형 정책 CapstoneApiGatewayDeploy로 연결했다.

VPC Link 및 스테이지 생성 과정에서 apigateway:TagResource 권한이
추가로 필요했다. 정책 수정 후에는 연결 상태와 기본 버전을 확인한다.

## 검증 완료

- ALB 대상의 Healthy 상태 확인
- 맥에서 API Gateway의 GET /health 호출 성공
- HTTP 200과 {"status":"UP"} 응답 확인

이 검증은 상태 확인 API의 통신 경로를 검증한 것이다.
사진·폴더 API와 S3·DynamoDB 접근 검증은 별도로 진행한다.