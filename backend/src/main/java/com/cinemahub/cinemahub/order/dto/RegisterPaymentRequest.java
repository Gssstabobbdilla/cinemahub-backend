package com.cinemahub.cinemahub.order.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterPaymentRequest(
        @NotBlank @Size(max = 30) String paymentMethod
) {
}