package com.aiot.common.security;

import com.aiot.common.api.ResultCode;
import com.aiot.common.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * 设备密钥落库保护编解码器（Implements [AC-4.2]）。
 *
 * <p>目标：{@code device_credential.device_secret} 落库内容不再可被直接读取使用，防止拖库后明文泄漏；
 * 同时不影响 EMQX 设备认证——认证链路需要 {@code deviceSecret} 原文参与
 * {@code HmacSHA256(clientid, deviceSecret)}，因此采用「可逆加密落库 + 单向指纹」方案：</p>
 * <ul>
 *     <li>{@code device_secret}：AES-256-GCM 密文（前缀 {@code enc:v1:}），密钥只来自环境变量，与 DB 分离；</li>
 *     <li>{@code device_secret_hash}：SHA-256 指纹，用于完整性/审计比对，不可逆；</li>
 *     <li>历史明文数据（无前缀）自动向后兼容，读路径原样返回。</li>
 * </ul>
 *
 * <p>密钥来源：{@code aiot.security.device-secret-key}（环境变量 {@code AIOT_DEVICE_SECRET_KEY}）。
 * 未配置时默认 fail-fast（拒绝降级明文落库）；仅当 {@code aiot.security.device-secret-required=false}
 * 显式放行时，才降级为明文透传并打印告警——仅允许开发/联调使用，生产必须配置 ≥32 位强密钥。</p>
 */
@Slf4j
@Component
public class DeviceSecretCodec {

    /** 密文前缀，用于区分历史明文并支持后续算法升级。 */
    public static final String PROTECTED_PREFIX = "enc:v1:";

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int GCM_TAG_BITS = 128;
    private static final int IV_LENGTH = 12;
    private static final int STRONG_KEY_MIN_LENGTH = 32;

    private final SecretKeySpec key;
    private final boolean protectionEnabled;

    // Implements [BO-8] 密钥缺失时 fail-fast（secretRequired=true 默认拒绝降级明文落库）
    @Autowired
    public DeviceSecretCodec(@Value("${aiot.security.device-secret-key:}") String keyMaterial,
                             @Value("${aiot.security.device-secret-required:true}") boolean secretRequired) {
        if (!StringUtils.hasText(keyMaterial)) {
            if (secretRequired) {
                throw new IllegalStateException(
                        "aiot.security.device-secret-key 未配置且 aiot.security.device-secret-required=true，拒绝降级明文落库");
            }
            this.key = null;
            this.protectionEnabled = false;
            log.warn("[AC-4.2] aiot.security.device-secret-key 未配置，设备密钥将以明文落库；"
                    + "仅限开发/联调，生产必须配置 ≥{} 位强密钥", STRONG_KEY_MIN_LENGTH);
            return;
        }
        if (keyMaterial.length() < STRONG_KEY_MIN_LENGTH) {
            throw new IllegalStateException(
                    "aiot.security.device-secret-key must be configured with a strong value, minLength=" + STRONG_KEY_MIN_LENGTH);
        }
        this.key = new SecretKeySpec(sha256(keyMaterial), "AES");
        this.protectionEnabled = true;
    }

    /**
     * 便捷构造器（等价 {@code secretRequired=false}），仅供测试/显式降级场景使用；
     * 生产装配请使用带 {@code secretRequired} 的构造器以保持 fail-fast 语义。
     */
    public DeviceSecretCodec(String keyMaterial) {
        this(keyMaterial, false);
    }

    /** 是否启用密文落库保护（生产应始终为 true）。 */
    public boolean isProtectionEnabled() {
        return protectionEnabled;
    }

    /**
     * 落库前保护：启用时返回 {@code enc:v1:} 前缀密文，否则原样返回（开发降级）。
     */
    public String protect(String plain) {
        if (!StringUtils.hasText(plain) || !protectionEnabled) {
            return plain;
        }
        try {
            byte[] iv = new byte[IV_LENGTH];
            new SecureRandom().nextBytes(iv);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] cipherText = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] payload = ByteBuffer.allocate(iv.length + cipherText.length).put(iv).put(cipherText).array();
            return PROTECTED_PREFIX + Base64.getEncoder().encodeToString(payload);
        } catch (GeneralSecurityException ex) {
            throw new BusinessException(ResultCode.FAILED, "设备密钥加密失败");
        }
    }

    /**
     * 读取还原：密文解密为原文；无前缀的历史明文原样返回。
     */
    public String reveal(String stored) {
        if (!StringUtils.hasText(stored) || !stored.startsWith(PROTECTED_PREFIX)) {
            return stored;
        }
        if (!protectionEnabled) {
            throw new BusinessException(ResultCode.FAILED,
                    "设备密钥已加密落库，但未配置解密密钥 aiot.security.device-secret-key");
        }
        try {
            byte[] payload = Base64.getDecoder().decode(stored.substring(PROTECTED_PREFIX.length()));
            ByteBuffer buffer = ByteBuffer.wrap(payload);
            byte[] iv = new byte[IV_LENGTH];
            buffer.get(iv);
            byte[] cipherText = new byte[buffer.remaining()];
            buffer.get(cipherText);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
            return new String(cipher.doFinal(cipherText), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            throw new BusinessException(ResultCode.FAILED, "设备密钥解密失败");
        }
    }

    /**
     * 计算明文设备密钥的 SHA-256 指纹（不可逆），用于落库完整性/审计比对。
     */
    public String fingerprint(String plain) {
        if (plain == null) {
            return null;
        }
        return HexFormat.of().formatHex(sha256(plain));
    }

    private byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
