package com.spring.billiardsserver.Service;

import com.spring.billiardsserver.Util.ShotEngine;
import com.spring.billiardsserver.domain.Dto.PlanRequestDto;
import com.spring.billiardsserver.domain.Dto.PlanResponseDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class PlanService {

    private final ShotEngine shotEngine;

    public PlanResponseDto plan(PlanRequestDto requestDto) {
        log.info("Received plan request: {}", requestDto);
        return shotEngine.calculate(requestDto);
    }
}
