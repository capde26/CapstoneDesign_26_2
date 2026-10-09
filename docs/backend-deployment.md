# 백엔드 개발 환경 배포

## 배포 구성

- 리전: ap-northeast-2
- EC2: i-0ebb1f1ed7e5d9e24
- 접속: AWS 콘솔의 EC2 Session Manager
- IAM 역할: capstone-gallery-dev-backend
- 이미지: 967307910041.dkr.ecr.ap-northeast-2.amazonaws.com/capstone-gallery-dev-backend:2a9e2b3
- 컨테이너: capstone-backend
- 포트: 8080
- 환경변수 파일: /opt/capstone-gallery/backend.env
- 재시작 정책: unless-stopped

## 상태 확인

Session Manager로 접속한 EC2 터미널에서 실행한다.

```bash
sudo docker ps -a --filter name=capstone-backend
sudo docker logs --tail 80 capstone-backend
curl -i http://localhost:8080/health
```

정상 상태에서는 /health가 {"status":"UP"}을 반환한다.

## 재시작

```bash
sudo docker restart capstone-backend
sudo docker logs --tail 80 capstone-backend
```

Spring Boot 시작 완료 후 상태를 확인한다.

```bash
curl -i http://localhost:8080/health
```

## 검증 완료

- Session Manager 접속
- Docker 실행 및 부팅 시 자동 시작
- ECR 이미지 다운로드와 컨테이너 실행
- 컨테이너 재시작 후 /health 정상 응답
- EC2 IAM 역할 확인
- unless-stopped 재시작 정책 확인

## 남은 작업

- S3·DynamoDB 기능이 포함된 백엔드 배포
- 애플리케이션을 통한 S3·DynamoDB 실제 접근 검증

## Terraform 관리 참고

기존 EC2의 Launch Template 참조 버전은 "2"로 고정했다.
버전을 변경할 때는 terraform plan에서 EC2 교체 여부를 확인한다.