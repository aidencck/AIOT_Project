package com.aiot.common.security;

import com.aiot.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeviceSecretCodecTest {

    private static final String STRONG_KEY = "unit-test-device-secret-key-0123456789";
    private static final String PLAIN = "a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6";

    @Test
    void protectAndReveal_shouldRoundTripWhenKeyConfigured() {
        DeviceSecretCodec codec = new DeviceSecretCodec(STRONG_KEY);

        String stored = codec.protect(PLAIN);

        assertTrue(codec.isProtectionEnabled());
        assertTrue(stored.startsWith(DeviceSecretCodec.PROTECTED_PREFIX));
        assertNotEquals(PLAIN, stored);
        assertEquals(PLAIN, codec.reveal(stored));
    }

    @Test
    void protect_shouldProduceDifferentCipherTextPerCall() {
        DeviceSecretCodec codec = new DeviceSecretCodec(STRONG_KEY);

        // GCM 每次随机 IV，密文不可重复（防重放/字典比对）
        assertNotEquals(codec.protect(PLAIN), codec.protect(PLAIN));
    }

    @Test
    void reveal_shouldPassThroughLegacyPlainText() {
        DeviceSecretCodec codec = new DeviceSecretCodec(STRONG_KEY);

        assertEquals(PLAIN, codec.reveal(PLAIN));
    }

    @Test
    void protect_shouldDegradeToPlainTextWhenKeyMissing() {
        DeviceSecretCodec codec = new DeviceSecretCodec("");

        assertFalse(codec.isProtectionEnabled());
        assertEquals(PLAIN, codec.protect(PLAIN));
        assertEquals(PLAIN, codec.reveal(PLAIN));
    }

    @Test
    void reveal_shouldFailFastWhenCipherTextPresentButKeyMissing() {
        DeviceSecretCodec codec = new DeviceSecretCodec("");
        String cipher = new DeviceSecretCodec(STRONG_KEY).protect(PLAIN);

        assertThrows(BusinessException.class, () -> codec.reveal(cipher));
    }

    @Test
    void constructor_shouldRejectWeakKey() {
        assertThrows(IllegalStateException.class, () -> new DeviceSecretCodec("short-key"));
    }

    @Test
    void constructor_shouldFailFastWhenKeyMissingAndSecretRequired() {
        // Implements [BO-8]：默认 secretRequired=true，密钥缺失即拒绝降级明文落库
        assertThrows(IllegalStateException.class, () -> new DeviceSecretCodec("", true));
    }

    @Test
    void constructor_shouldDegradeToPlainTextWhenKeyMissingAndSecretNotRequired() {
        DeviceSecretCodec codec = new DeviceSecretCodec("", false);

        assertFalse(codec.isProtectionEnabled());
        assertEquals(PLAIN, codec.protect(PLAIN));
    }

    @Test
    void fingerprint_shouldBeStableSha256Hex() {
        DeviceSecretCodec codec = new DeviceSecretCodec(STRONG_KEY);

        String fingerprint = codec.fingerprint(PLAIN);

        assertEquals(64, fingerprint.length());
        assertEquals(fingerprint, codec.fingerprint(PLAIN));
        assertNotEquals(fingerprint, codec.fingerprint("other"));
        assertNull(codec.fingerprint(null));
    }
}
