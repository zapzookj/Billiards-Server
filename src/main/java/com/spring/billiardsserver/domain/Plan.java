package com.spring.billiardsserver.domain;

import java.util.List;

public record Plan(
    // 추천 해법
    String id, // 플랜 식별자 (예 : 다이렉트, 원쿠션 등)
    List<String> order, // 맞힐 빨간 공 순서
    double thickness, // 추천 두께 (0.25 = 1/4, 0.5 = 1/2 등)
    Tip tip, // 추천 당점
    String speed, // 추천 스트로크 세기 (soft, medium, hard)
    String contact, // 끌어치기 or 밀어치기
    List<String> cushions, // 사용 쿠션 라벨 (left, right, top, bottom 중 일부, 원 쿠션이면 1개, 다이렉트면 빈 배열)
    BallPos aim, // 첫 목적구 접촉 목표점 (UI 에서 "어디를 겨냥하냐"를 시각화하기 위해 사용)
    List<double[]> polyLine, // 큐볼 경로의 점열 (UI 를 통해 이 점들을 선으로 랜더링하면 궤적을 시각화 가능)
    Risk risk,
    double score, // 로직이 평가한 종합 점수 (높을수록 추천)
    String notes

) {}
