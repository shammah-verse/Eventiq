package com.eventiq.backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Cloudflare R2 (S3-compatible) configuration. Deliberately NOT validated
 * at startup the way JwtProperties is — R2 is only needed by media/, and
 * failing the entire application's boot because one module's third-party
 * credentials are unset would block anyone working on auth/vendor/event
 * from running the app locally. MediaService validates completeness lazily,
 * the first time it's actually asked to do something, and fails clearly at
 * that point instead.
 */
@Component
@ConfigurationProperties(prefix = "app.r2")
public class R2Properties {

    private String accountId;
    private String accessKeyId;
    private String secretAccessKey;
    private String bucketName;
    private String publicBaseUrl;
    private int uploadUrlTtlMinutes = 10;

    public boolean isConfigured() {
        return notBlank(accountId) && notBlank(accessKeyId) && notBlank(secretAccessKey) && notBlank(bucketName);
    }

    private boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    public String endpoint() {
        return "https://" + accountId + ".r2.cloudflarestorage.com";
    }

    public String getAccountId() {
        return accountId;
    }

    public void setAccountId(String accountId) {
        this.accountId = accountId;
    }

    public String getAccessKeyId() {
        return accessKeyId;
    }

    public void setAccessKeyId(String accessKeyId) {
        this.accessKeyId = accessKeyId;
    }

    public String getSecretAccessKey() {
        return secretAccessKey;
    }

    public void setSecretAccessKey(String secretAccessKey) {
        this.secretAccessKey = secretAccessKey;
    }

    public String getBucketName() {
        return bucketName;
    }

    public void setBucketName(String bucketName) {
        this.bucketName = bucketName;
    }

    public String getPublicBaseUrl() {
        return publicBaseUrl;
    }

    public void setPublicBaseUrl(String publicBaseUrl) {
        this.publicBaseUrl = publicBaseUrl;
    }

    public int getUploadUrlTtlMinutes() {
        return uploadUrlTtlMinutes;
    }

    public void setUploadUrlTtlMinutes(int uploadUrlTtlMinutes) {
        this.uploadUrlTtlMinutes = uploadUrlTtlMinutes;
    }
}
