package com.spring.billiardsserver.Util;

import com.spring.billiardsserver.domain.*;
import com.spring.billiardsserver.domain.Dto.PlanRequestDto;
import com.spring.billiardsserver.domain.Dto.PlanResponseDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Component
@RequiredArgsConstructor
public class ShotEngine {

    private final Geometry geometry;
    private static final List<String> WALLS = List.of("left", "right", "top", "bottom");

    public PlanResponseDto calculate(PlanRequestDto requestDto) {
        TableSpec t = requestDto.tableSpec() == null ? TableSpec.defaultSpec() : requestDto.tableSpec();

        BallPos cue = requestDto.balls().cue();
        BallPos opp = requestDto.balls().opp();
        List<BallPos> reds = requestDto.balls().reds();

        List<Plan> candidates = new ArrayList<>();
        int[][] orders = new int[][]{{0, 1}, {1, 0}};

        for (int[] order : orders) {
            BallPos rA = reds.get(order[0]);
            BallPos rB = reds.get(order[1]);

            // 1) 다이렉트
            Plan direct = directPlan(cue, rA, rB, opp, t, order);
            if (direct != null) candidates.add(direct);

            // 2) 원 쿠션
            for (String wall : WALLS) {
                Plan oneC = oneCushionPlan(cue, rA, rB, opp, t, order, wall);
                if (oneC != null) candidates.add(oneC);
            }
        }

        // score 를 내림차순으로 정렬하여 top 3를 반환
        candidates.sort(Comparator.comparingDouble(Plan::score).reversed());
        int k = Math.min(3, candidates.size());
        return new PlanResponseDto(new ArrayList<>(candidates.subList(0, k)));
    }

    private Plan directPlan(BallPos cue, BallPos rA, BallPos rB, BallPos opp, TableSpec t, int[] order) {
//        if (geometry.segmentHitsBall(cue, aim, opp, t.ballR()) || geometry.segmentHitsBall(aim, rB, opp, t.ballR())) {
//            return null;
//        }

        double angle = geometry.angleDeg(rA, cue, rB);
        double thick = geometry.thicknessFromDeflection(angle);
        double kiss = kissRisk(cue, rA, rB);
        BallPos aim = geometry.aimWithThickness(cue, rA, rB, t.ballR(), thick);
        double pathLen = geometry.dist(cue, aim) + geometry.dist(aim, rB);
        String speed = speedFromPathLen(pathLen);
        String contact = contactStyle(cue, rA, rB);

        List<double[]> poly = new ArrayList<>();
        poly.add(new double[]{cue.x(), cue.y()});
        poly.add(new double[]{aim.x(), aim.y()});
        poly.add(new double[]{rB.x(), rB.y()});

        double distScore = 1.0 / (1.0 + geometry.dist(aim, rB)); // 첫 접촉 후 두 번째까지 짧을수록 유리
        double cushionPenalty = 0.1; // 직접은 쿠션 0개이므로 무의미
        double riskPenalty = kiss * 0.5; // 필요에 따라 가중치 튜닝

        double score = geometry.clamp(0.2 + 0.6 * distScore + 0.2 * (1.0 - riskPenalty) - cushionPenalty, 0.0, 1.0);

        return new Plan(
            "direct",
            List.of("red" + order[0], "red" + order[1]),
            thick,
            new Tip("top", "none", 1),
            speed,
            contact,
            List.of(),
            aim,
            poly,
            new Risk(kiss, 0.0),
            score,
            "direct 공략"
        );
    }

    private Plan oneCushionPlan(BallPos cue, BallPos rA, BallPos rB, BallPos opp, TableSpec t, int[] order, String wall) {
        // 미러링으로 히트 포인트 추정
        BallPos mirrored = geometry.mirror(rB, wall, t);

        BallPos hit = geometry.lineToWallIntersection(rA, mirrored, wall, t);
        if (hit == null) return null;
        hit = geometry.clampToTable(hit, t);

        // 두께 추정
        double angle = geometry.angleDeg(rA, cue, hit);
        double thick = geometry.thicknessFromDeflection(angle);
        // 첫 공 에임 포인트
        BallPos aim = geometry.aimWithThickness(cue, rA, hit, t.ballR(), thick);

        if (geometry.segmentHitsBall(cue, aim, opp, t.ballR())) return null;
        if (geometry.segmentHitsBall(rA, hit, opp, t.ballR())) return null;
        if (geometry.segmentHitsBall(hit, rB, opp, t.ballR())) return null;

        // 키스 위험 & 경로 길이
        double kiss = kissRisk(cue, rA, hit) * 0.8; // cushion route는 보통 키스 위험 조금 낮음
        double oppTouch = 0.0;
        double pathLen = geometry.dist(cue, aim) + geometry.dist(rA, hit) + geometry.dist(hit, rB);
        String speed = speedFromPathLen(pathLen);
        String contact = contactStyle(cue, rA, hit);

        // 스코어링
        double lenScore = 1.0 / (1.0 + pathLen); // shorter better
        double cushionPenalty = 0.0; // exactly 1 cushion — neutral
        double riskPenalty = 0.5 * kiss + 0.3 * oppTouch;

        double score = geometry.clamp(0.25 + 0.55 * lenScore + 0.20 * (1.0 - riskPenalty) - cushionPenalty, 0.0, 1.0);

        List<double[]> poly = createPoly(cue, aim, hit, rB);

        // 팁(당점) 추천
        Tip tip = tipForWall(wall);

        return new Plan(
            "oneC_" + wall,
            List.of("red" + order[0], "red" + order[1]),
            thick,
            tip,
            speed,
            contact,
            List.of(wall),
            aim,
            poly,
            new Risk(kiss, oppTouch),
            score,
            "원쿠션(" + wall + ")"
        );
    }

    private Tip tipForWall(String wall) {
        // simple mapping: left/right cushion -> use side towards that wall
        return switch (wall) {
            case "left" -> new Tip("top", "left", 1);
            case "right" -> new Tip("top", "right", 1);
            case "top" -> new Tip("top", "none", 1);
            case "bottom" -> new Tip("top", "none", 1);
            default -> new Tip("top", "none", 1);
        };
    }

    private double kissRisk(BallPos cue, BallPos rA, BallPos next) {
        double ang = geometry.angleDeg(rA, cue, next); // degrees
        double d = geometry.dist(rA, next);
        double angRisk = (ang < 15) ? 0.6 : (ang < 25 ? 0.35 : 0.15);
        double distRisk = d < 0.25 ? 0.5 : (d < 0.5 ? 0.3 : 0.1);
        return geometry.clamp(angRisk + distRisk - 0.1, 0.0, 1.0);
    }

    private List<double[]> createPoly(BallPos cue, BallPos aim, BallPos hit, BallPos rB) {
        List<double[]> poly = new ArrayList<>();
        poly.add(new double[]{cue.x(), cue.y()});
        poly.add(new double[]{aim.x(), aim.y()});
        poly.add(new double[]{hit.x(), hit.y()});
        poly.add(new double[]{rB.x(), rB.y()});
        return poly;
    }

    private String speedFromPathLen(double L){
        if (L < 0.8) return "soft";
        if (L < 1.6) return "medium";
        return "hard";
    }
    private String contactStyle(BallPos cue, BallPos rA, BallPos toward){
        double ix = rA.x() - cue.x(), iy = rA.y() - cue.y();
        double ox = toward.x() - rA.x(), oy = toward.y() - rA.y();
        double cos = (ix * ox + iy * oy) / Math.max(1e-9, Math.hypot(ix, iy) * Math.hypot(ox, oy));
        return (cos >= 0) ? "밀어치기" : "끌어치기";
    }
}
