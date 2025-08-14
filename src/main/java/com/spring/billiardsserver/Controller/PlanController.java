package com.spring.billiardsserver.Controller;

import com.spring.billiardsserver.Service.AiPlanService;
import com.spring.billiardsserver.Service.PlanService;
import com.spring.billiardsserver.domain.Dto.PlanRequestDto;
import com.spring.billiardsserver.domain.Dto.PlanResponseDto;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api")
public class PlanController {

    private final PlanService planService;
    private final AiPlanService aiPlanService;

    @PostMapping("/plan")
    public PlanResponseDto plan(@RequestBody PlanRequestDto requestDto) {
        return planService.plan(requestDto);
    }

    @PostMapping("/plan-ai")
    public PlanResponseDto planByAI(@RequestBody PlanRequestDto requestDto) {
        return aiPlanService.planByAI(requestDto);
    }
}
