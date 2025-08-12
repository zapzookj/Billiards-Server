package com.spring.billiardsserver.domain.Dto;

import com.spring.billiardsserver.domain.BallPos;

import java.util.List;

public record Balls(
    // 현재 공들의 배치
    BallPos cue, // 내가 쳐야하는 큐볼 위치 (ex : 흰색 구)
    BallPos opp, // 상대 큐볼 위치 (ex : 노란 구)
    List<BallPos> reds // 빨간 공 2개의 위치
) {
}
