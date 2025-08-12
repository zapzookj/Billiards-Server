package com.spring.billiardsserver.Service;

import com.spring.billiardsserver.Util.ShotEngine;
import com.spring.billiardsserver.domain.Dto.PlanRequestDto;
import com.spring.billiardsserver.domain.Dto.PlanResponseDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PlanService {

    private final ShotEngine shotEngine;

    public PlanResponseDto plan(PlanRequestDto requestDto) {
        return shotEngine.calculate(requestDto);
    }
}
