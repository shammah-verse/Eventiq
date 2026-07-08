package com.eventiq.backend.config;

import java.net.URI;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/**
 * Configures the S3-compatible client/presigner pointed at Cloudflare R2.
 * Both beans are created even if {@link R2Properties} is incomplete —
 * constructing an SDK client with blank credentials doesn't itself fail;
 * the actual failure (a clear, caller-facing one) happens in MediaService
 * when someone tries to use them. R2 has no real AWS region, so we use the
 * "auto" placeholder, which R2 accepts and ignores.
 */
@Configuration
@RequiredArgsConstructor
public class R2Config {

    private static final String R2_REGION_PLACEHOLDER = "auto";

    private final R2Properties r2Properties;

    @Bean
    public S3Client r2Client() {
        return S3Client.builder()
                .region(Region.of(R2_REGION_PLACEHOLDER))
                .endpointOverride(URI.create(safeEndpoint()))
                .credentialsProvider(credentialsProvider())
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
                .build();
    }

    @Bean
    public S3Presigner r2Presigner() {
        return S3Presigner.builder()
                .region(Region.of(R2_REGION_PLACEHOLDER))
                .endpointOverride(URI.create(safeEndpoint()))
                .credentialsProvider(credentialsProvider())
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
                .build();
    }

    private StaticCredentialsProvider credentialsProvider() {
        String accessKey = r2Properties.getAccessKeyId() != null ? r2Properties.getAccessKeyId() : "";
        String secretKey = r2Properties.getSecretAccessKey() != null ? r2Properties.getSecretAccessKey() : "";
        return StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKey, secretKey));
    }

    private String safeEndpoint() {
        // A syntactically valid placeholder URI so bean construction never
        // fails even with no account id configured yet — real requests
        // through an unconfigured client are rejected by MediaService
        // before they'd ever reach here.
        return r2Properties.getAccountId() != null && !r2Properties.getAccountId().isBlank()
                ? r2Properties.endpoint()
                : "https://unconfigured.r2.cloudflarestorage.com";
    }
}
