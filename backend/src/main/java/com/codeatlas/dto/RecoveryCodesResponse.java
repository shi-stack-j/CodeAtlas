package com.codeatlas.dto;

import java.util.List;

/**
 * Response returned when one-time backup recovery codes are regenerated.
 */
public record RecoveryCodesResponse(
        List<String> recoveryCodes,
        String message
) {
}
