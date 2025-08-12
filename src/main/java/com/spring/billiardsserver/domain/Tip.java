package com.spring.billiardsserver.domain;

public record Tip(
    // 추천 당점(팁) 정보
    String v, // 수직 회전 (top, center, bottom)
    String h, // 수평 회전 (left, right, none)
    int amount // 팁 강도 (정수 팁 단위)
) {
}
