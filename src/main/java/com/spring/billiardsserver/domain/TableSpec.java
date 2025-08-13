package com.spring.billiardsserver.domain;

public record TableSpec(double w, double h, double ballR) {
    /*
    테이블(당구대)의 정규화 스펙,
    4구 중대가 기본 값
     */
    public static TableSpec defaultSpec(){
        return new TableSpec(2.0, 1.0, 30.75/1224.0);
    }
}
