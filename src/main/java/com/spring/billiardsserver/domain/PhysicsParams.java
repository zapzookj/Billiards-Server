package com.spring.billiardsserver.domain;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class PhysicsParams {
    // --- 쿠션 반사 보정 (이상반사에 더해지는 각도 보정, degree) ---
    // θ_reflected = θ_mirror + k0 + kSide*sideSign*f(inc) + kSpeed*|v| + kRoll*rollRatio
    private double k0 = 0.0;          // 상수 보정
    private double kSide = 0.10;      // 사이드팁(±1~2팁)의 영향 크기 (deg/tip 상수화 가정)
    private double kSpeed = 0.00;     // 속도 영향(간단화: hard=1, medium=0.5, soft=0.2 등으로 매핑)
    private double kInc  = 0.01;      // 입사각 의존( deg당 가중 ) : f(incidenceDeg)=1+kInc*deg
    private double kRoll = 0.0;       // 구름/미끄럼 비율 영향(간단화: top=1, center=0, bottom=-1)

    // --- 감속/마찰(아주 단순화) ---
    // 거리 기반 스피드 감쇠 비율(정밀 물리가 아니고 경량 근사)
    private double rollDecayPerUnit = 0.10; // 1.0 길이 당 속도 10% 감소 근사

    // --- 쓰로우(1적구 충돌 시 큐볼 진행방향 약간 비틀림) ---
    private double throwDegAtThick = 1.0; // 두꺼울수록 +deg (간단 근사)

    public static PhysicsParams defaults() {
        return new PhysicsParams();
    }
}