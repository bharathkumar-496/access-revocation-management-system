package com.arms.dto;

import jakarta.validation.constraints.Size;

/** Optional body for grant and revoke. */
public record AccessChangeRequest(@Size(max = 500) String reason) {
}
