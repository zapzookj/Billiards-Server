package com.spring.billiardsserver.domain;

import java.util.List;

public record Plan(
    String id,
    List<String> order,
    double thickness,
    Tip tip,
    String speed,
    List<String> cushions,
    BallPos aim,
    List<double[]> polyLine,
    Risk risk,
    double score,
    String notes

) {}
