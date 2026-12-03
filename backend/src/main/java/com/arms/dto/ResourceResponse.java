package com.arms.dto;

import java.time.Instant;

public record ResourceResponse(String title, String content, Instant servedAt) {
}
