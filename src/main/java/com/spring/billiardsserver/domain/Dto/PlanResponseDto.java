package com.spring.billiardsserver.domain.Dto;

import com.spring.billiardsserver.domain.Plan;

import java.util.List;

public record PlanResponseDto(List<Plan> plans) {
}
