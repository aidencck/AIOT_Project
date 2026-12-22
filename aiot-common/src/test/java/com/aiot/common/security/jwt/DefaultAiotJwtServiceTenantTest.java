package com.aiot.common.security.jwt;

import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class DefaultAiotJwtServiceTenantTest {

    @Test
    void shouldIncludeTenantClaimWhenTenantProvided() {
        DefaultAiotJwtService jwtService = new DefaultAiotJwtService(buildProperties());

        String token = jwtService.issueUserToken("u-3001", "gu-3001", "13800000000", "home-001");
        Claims claims = jwtService.verify(token);

        assertEquals("home-001", claims.get("tenant_id", String.class));
    }

    @Test
    void shouldNotIncludeTenantClaimForLegacyThreeArgOverload() {
        DefaultAiotJwtService jwtService = new DefaultAiotJwtService(buildProperties());

        String token = jwtService.issueUserToken("u-3002", "gu-3002", "13800000001");
        Claims claims = jwtService.verify(token);

        assertNull(claims.get("tenant_id", String.class));
        assertEquals("u-3002", claims.getSubject());
    }

    @Test
    void shouldNotIncludeTenantClaimWhenTenantBlank() {
        DefaultAiotJwtService jwtService = new DefaultAiotJwtService(buildProperties());

        String token = jwtService.issueUserToken("u-3003", "gu-3003", "13800000002", "   ");
        Claims claims = jwtService.verify(token);

        assertNull(claims.get("tenant_id", String.class));
    }

    private AiotJwtProperties buildProperties() {
        AiotJwtProperties properties = new AiotJwtProperties();
        properties.setSecret("0123456789abcdef0123456789abcdef");
        properties.setIssuer("aiot");
        properties.setAudience("aiot-clients");
        properties.setRequireJti(true);
        properties.setClockSkewSeconds(60L);
        properties.setExpiration(3600_000L);
        return properties;
    }
}
