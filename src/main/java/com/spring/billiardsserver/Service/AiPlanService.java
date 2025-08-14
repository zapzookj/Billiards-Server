package com.spring.billiardsserver.Service;

import com.spring.billiardsserver.client.OpenAIClient;
import com.spring.billiardsserver.domain.Dto.PlanRequestDto;
import com.spring.billiardsserver.domain.Dto.PlanResponseDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AiPlanService {
    private final OpenAIClient openAIClient;

    public PlanResponseDto planByAI(PlanRequestDto requestDto) {
        return openAIClient.askForPlan(requestDto);
    }
}
