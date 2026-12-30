package com.seatlock.dto;

import jakarta.validation.constraints.*;

public class HoldRequest {

    @NotBlank @Size(max = 64)
    private String userId;
    @NotNull @Positive
    private Long seatId;

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public Long getSeatId() { return seatId; }
    public void setSeatId(Long seatId) { this.seatId = seatId; }
}
