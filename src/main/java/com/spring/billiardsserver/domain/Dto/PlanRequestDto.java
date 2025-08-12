package com.spring.billiardsserver.domain.Dto;

import com.spring.billiardsserver.domain.TableSpec;

public record PlanRequestDto(
    String game,
    TableSpec tableSpec,
    Balls balls
) {
}
