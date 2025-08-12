package com.spring.billiardsserver.domain;

public record BallPos(
    double x, double y // 공의 2D 위치 (x : 가로 좌표, y : 세로 좌표)
) {
}
