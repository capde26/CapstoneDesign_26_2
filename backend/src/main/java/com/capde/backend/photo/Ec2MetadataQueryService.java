
package com.capde.backend.photo;

import com.capde.backend.photo.dto.PhotoUrlMetadataResponse;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import java.util.Objects;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

@Service
public class Ec2MetadataQueryService {

    private static final String IMDS_BASE_URL =
            "http://169.254.169.254";

    private static final int MAX_RESPONSE_SIZE = 16 * 1024;

    private final HttpClient httpClient;


    @Autowired
    public Ec2MetadataQueryService() {
        this(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build());
    }

    // 단위 테스트에서 Mock HttpClient를 전달하기 위한 생성자
    Ec2MetadataQueryService(HttpClient httpClient) {
        this.httpClient = Objects.requireNonNull(httpClient);
    }


    public PhotoUrlMetadataResponse query(String imageUrl) {

        // 허용된 EC2 메타데이터 URL인지 확인
        Ec2MetadataType type =
                Ec2MetadataType.fromImageUrl(imageUrl)
                        .orElseThrow(() -> new PhotoUploadException(
                                HttpStatus.BAD_REQUEST,
                                "INVALID_METADATA_URL",
                                "허용되지 않은 EC2 메타데이터 URL입니다."
                        ));

        // 검증된 유형의 고정 경로만 사용
        URI targetUri = URI.create(
                IMDS_BASE_URL + type.getPath()
        );

        HttpRequest request = HttpRequest.newBuilder()
                .uri(targetUri)
                .timeout(Duration.ofSeconds(5))
                .GET()
                .build();

        try {
            HttpResponse<InputStream> response =
                    httpClient.send(
                            request,
                            HttpResponse.BodyHandlers.ofInputStream()
                    );

            int statusCode = response.statusCode();

            try (InputStream input = response.body()) {

                byte[] bytes = input.readNBytes(
                        MAX_RESPONSE_SIZE + 1
                );

                if (bytes.length > MAX_RESPONSE_SIZE) {
                    throw new PhotoUploadException(
                            HttpStatus.BAD_GATEWAY,
                            "METADATA_RESPONSE_TOO_LARGE",
                            "메타데이터 응답 크기가 제한을 초과했습니다."
                    );
                }

                Object result = null;

                if (statusCode == 200) {
                    result = new String(
                            bytes,
                            StandardCharsets.UTF_8
                    ).trim();
                }

                return new PhotoUrlMetadataResponse(
                        "SSRF-C",
                        type.getTypeName(),
                        statusCode,
                        result
                );
            }

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();

            throw new PhotoUploadException(
                    HttpStatus.BAD_GATEWAY,
                    "METADATA_FETCH_FAILED",
                    "메타데이터 조회가 중단되었습니다."
            );

        } catch (IOException e) {
            throw new PhotoUploadException(
                    HttpStatus.BAD_GATEWAY,
                    "METADATA_FETCH_FAILED",
                    "EC2 메타데이터를 조회하지 못했습니다."
            );
        }
    }
}
