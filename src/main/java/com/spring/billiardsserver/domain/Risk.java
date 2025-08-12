package com.spring.billiardsserver.domain;

public record Risk(
    // 리스크 힌트 (0~1 점수, 클수록 위험)
    double kiss, // 키스 위험도
    double oppTouch // 상대 큐볼 접촉(빡) 위험도
) {
}
