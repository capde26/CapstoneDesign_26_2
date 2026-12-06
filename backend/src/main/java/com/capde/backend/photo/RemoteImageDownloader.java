
package com.capde.backend.photo;

import org.apache.hc.client5.http.DnsResolver;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.util.Timeout;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.apache.hc.client5.http.config.ConnectionConfig;

import java.io.IOException;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.Locale;

@Component
public class RemoteImageDownloader {

    private static final int MAX_SIZE = 10 * 1024 * 1024;

    public record DownloadedImage(
            byte[] bytes,
            String contentType) {
    }

    public DownloadedImage download(String imageUrl) {
        URI uri = validateUrl(imageUrl);
        String host = uri.getHost();

        InetAddress[] addresses;
        try {
            addresses = InetAddress.getAllByName(host);
        } catch (UnknownHostException e) {
            throw invalidUrl();
        }

        if (addresses.length == 0
                || Arrays.stream(addresses).anyMatch(a -> !isPublicIp(a))) {
            throw invalidUrl();
        }

        // 검증된 IP 주소만 실제 연결에 사용
        DnsResolver resolver = new DnsResolver() {
            @Override
            public InetAddress[] resolve(String requestedHost)
                    throws UnknownHostException {
                if (!host.equalsIgnoreCase(requestedHost)) {
                    throw new UnknownHostException("Host not allowed");
                }
                return addresses.clone();
            }

            @Override
            public String resolveCanonicalHostname(String requestedHost)
                    throws UnknownHostException {
                if (!host.equalsIgnoreCase(requestedHost)) {
                    throw new UnknownHostException("Host not allowed");
                }
                return host;
            }
        };

        var connectionManager = PoolingHttpClientConnectionManagerBuilder.create()
                .setDnsResolver(resolver)
                .setDefaultConnectionConfig(
                        ConnectionConfig.custom()
                                .setConnectTimeout(Timeout.ofSeconds(5))
                                .build())
                .build();

        try (var httpClient = HttpClients.custom()
                .setConnectionManager(connectionManager)
                .disableRedirectHandling()
                .disableAutomaticRetries()
                .disableContentCompression()
                .build()) {

            HttpGet request = new HttpGet(uri);

            request.setConfig(RequestConfig.custom()
                    .setResponseTimeout(Timeout.ofSeconds(10))
                    .build());

            return httpClient.execute(request, response -> {
                if (response.getCode() != 200
                        || response.getEntity() == null) {
                    throw invalidUrl();
                }

                var contentTypeHeader = response.getFirstHeader("Content-Type");

                String contentType = contentTypeHeader == null
                        ? ""
                        : contentTypeHeader.getValue()
                                .split(";", 2)[0]
                                .trim()
                                .toLowerCase(Locale.ROOT);

                if (!contentType.equals("image/jpeg")
                        && !contentType.equals("image/png")) {
                    throw invalidFileType();
                }

                var encoding = response.getFirstHeader("Content-Encoding");

                if (encoding != null
                        && !encoding.getValue().equalsIgnoreCase("identity")) {
                    throw invalidUrl();
                }

                if (response.getEntity().getContentLength() > MAX_SIZE) {
                    throw fileTooLarge();
                }

                byte[] bytes;

                try (InputStream input = response.getEntity().getContent()) {
                    bytes = input.readNBytes(MAX_SIZE + 1);
                }

                if (bytes.length > MAX_SIZE) {
                    throw fileTooLarge();
                }

                if (!matchesImageSignature(bytes, contentType)) {
                    throw invalidFileType();
                }

                return new DownloadedImage(bytes, contentType);
            });

        } catch (IOException e) {
            throw new PhotoUploadException(
                    HttpStatus.BAD_GATEWAY,
                    "IMAGE_FETCH_FAILED",
                    "이미지 URL에서 파일을 가져오지 못했습니다.");
        }
    }

    private URI validateUrl(String imageUrl) {
        if (imageUrl == null
                || imageUrl.isBlank()
                || imageUrl.length() > 2048) {
            throw invalidUrl();
        }

        try {
            URI uri = URI.create(imageUrl);

            String host = uri.getHost();

            if (!"https".equalsIgnoreCase(uri.getScheme())
                    || host == null
                    || !host.contains(".")
                    || !host.matches("[A-Za-z0-9.-]+")
                    || uri.getRawUserInfo() != null
                    || (uri.getPort() != -1 && uri.getPort() != 443)
                    || uri.getRawFragment() != null
                    || host.toLowerCase(Locale.ROOT).endsWith(".local")
                    || host.toLowerCase(Locale.ROOT).endsWith(".internal")
                    || host.toLowerCase(Locale.ROOT).endsWith(".localhost")) {
                throw invalidUrl();
            }

            return uri;

        } catch (IllegalArgumentException e) {
            throw invalidUrl();
        }
    }

    private boolean isPublicIp(InetAddress address) {
        if (address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {
            return false;
        }

        byte[] b = address.getAddress();

        if (address instanceof Inet4Address) {
            int a = b[0] & 255;
            int c = b[1] & 255;
            int d = b[2] & 255;

            return a >= 1 && a <= 223
                    && a != 10
                    && a != 127
                    && !(a == 100 && c >= 64 && c <= 127)
                    && !(a == 169 && c == 254)
                    && !(a == 172 && c >= 16 && c <= 31)
                    && !(a == 192 && c == 168)
                    && !(a == 192 && c == 0)
                    && !(a == 198 && (c == 18 || c == 19))
                    && !(a == 198 && c == 51 && d == 100)
                    && !(a == 203 && c == 0 && d == 113);
        }

        if (address instanceof Inet6Address) {
            // IPv6 글로벌 유니캐스트(2000::/3)만 허용
            boolean global = (b[0] & 0xE0) == 0x20;

            // 문서 예시용 2001:db8::/32 제외
            boolean documentation = (b[0] & 255) == 0x20
                    && (b[1] & 255) == 0x01
                    && (b[2] & 255) == 0x0d
                    && (b[3] & 255) == 0xb8;

            return global && !documentation;
        }

        return false;
    }

    private boolean matchesImageSignature(
            byte[] bytes, String contentType) {

        if (contentType.equals("image/jpeg")) {
            return bytes.length >= 3
                    && (bytes[0] & 255) == 0xFF
                    && (bytes[1] & 255) == 0xD8
                    && (bytes[2] & 255) == 0xFF;
        }

        byte[] pngSignature = {
                (byte) 0x89, 0x50, 0x4E, 0x47,
                0x0D, 0x0A, 0x1A, 0x0A
        };

        if (bytes.length < pngSignature.length) {
            return false;
        }

        for (int i = 0; i < pngSignature.length; i++) {
            if (bytes[i] != pngSignature[i]) {
                return false;
            }
        }

        return true;
    }

    private PhotoUploadException invalidUrl() {
        return new PhotoUploadException(
                HttpStatus.BAD_REQUEST,
                "INVALID_IMAGE_URL",
                "유효한 공개 HTTPS 이미지 URL이 아닙니다.");
    }

    private PhotoUploadException invalidFileType() {
        return new PhotoUploadException(
                HttpStatus.BAD_REQUEST,
                "INVALID_FILE_TYPE",
                "JPG, JPEG 또는 PNG 이미지 파일만 업로드할 수 있습니다.");
    }

    private PhotoUploadException fileTooLarge() {
        return new PhotoUploadException(
                HttpStatus.CONTENT_TOO_LARGE,
                null,
                "이미지 크기는 10MB 이하여야 합니다.");
    }
}
