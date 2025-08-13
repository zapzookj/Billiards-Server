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

            // 3) 투 쿠션
            for (String wall : WALLS) {
                for (String wall2 : WALLS) {
                    if (wall2.equals(wall)) continue;
                    Plan twoC = twoCushionPlan(cue, rA, rB, opp, t, order, wall, wall2);
                    if (twoC != null) candidates.add(twoC);
                }
            }

            // 4) 쓰리 쿠션
            for (String wall : WALLS) {
                for (String wall2 : WALLS) {
                    for (String wall3 : WALLS) {
                        if (wall2.equals(wall) || wall3.equals(wall2)) continue;
                        Plan threeC = threeCushionPlan(cue, rA, rB, opp, t, order, wall, wall2, wall3);
                        if (threeC != null) candidates.add(threeC);
                    }
                }
            }
        }

        // score 를 내림차순으로 정렬하여 top 3를 반환
        candidates.sort(Comparator.comparingDouble(Plan::score).reversed());
        int k = Math.min(3, candidates.size());
        return new PlanResponseDto(new ArrayList<>(candidates.subList(0, k)));
    }

    private Plan directPlan(BallPos cue, BallPos rA, BallPos rB, BallPos opp, TableSpec t, int[] order) {
        double angle = geometry.angleDeg(rA, cue, rB);
        double thick = geometry.thicknessContinuous(angle);
        double kiss = kissRisk(cue, rA, rB);
        BallPos aim = geometry.aimWithThickness(cue, rA, rB, t.ballR(), thick);
        double pathLen = geometry.dist(cue, aim) + geometry.dist(aim, rB);
        String speed = speedFromPathLen(pathLen);
        String contact = contactStyle(cue, rA, rB);

        if (geometry.segmentHitsBall(cue, aim, opp, t.ballR()) || geometry.segmentHitsBall(aim, rB, opp, t.ballR())) {
            return null;
        }

        List<double[]> poly = new ArrayList<>();
        poly.add(new double[]{cue.x(), cue.y()});
        poly.add(new double[]{aim.x(), aim.y()});
        poly.add(new double[]{rB.x(), rB.y()});

        double distScore = 1.0 / (1.0 + geometry.dist(aim, rB)); // 첫 접촉 후 두 번째까지 짧을수록 유리
        double cushionPenalty = 0.1; // 직접은 쿠션 0개이므로 무의미
        double riskPenalty = kiss * 0.5; // 필요에 따라 가중치 튜닝

        double score = geometry.clamp(0.2 + 0.6 * distScore + 0.2 * (1.0 - riskPenalty) - cushionPenalty, 0.0, 1.0);

        Tip tip = tipFor(contact, List.of());

        return new Plan(
            "direct",
            List.of("red" + order[0], "red" + order[1]),
            thick,
            tip,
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

        if (geometry.nearCorner(hit, t, 4.0)) return null;

        // 두께 추정
        double angle = geometry.angleDeg(rA, cue, hit);
        double thick = geometry.thicknessContinuous(angle);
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
        double lenScore = 1.0 / (1.0 + pathLen);
        double cushionPenalty = 0.0;
        double riskPenalty = 0.5 * kiss + 0.3 * oppTouch;

        double score = geometry.clamp(0.25 + 0.55 * lenScore + 0.20 * (1.0 - riskPenalty) - cushionPenalty, 0.0, 1.0);

        List<double[]> poly = createPoly(cue, aim, hit, rB);

        // 팁(당점) 추천
        Tip tip = tipFor(contact, List.of(wall));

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

    private Plan twoCushionPlan(BallPos cue, BallPos rA, BallPos rB, BallPos opp,
                                TableSpec t, int[] order, String wall, String wall2) {
//        BallPos m2 = geometry.mirror(rB, wall2, t);
//        BallPos m12 = geometry.mirror(m2, wall, t);
//        BallPos hit = geometry.lineToWallIntersection(rA, m12, wall, t);
//        if (hit == null || geometry.nearCorner(hit, t, 4.0)) return null;
//        hit = geometry.clampToTable(hit, t);
//
//        double dir1x = m2.x() - hit.x();
//        double dir1y = m2.y() - hit.y();
//        BallPos hit2 = geometry.nextWallHit(hit, dir1x, dir1y, wall2, t);
//        if (hit2 == null) return null;
//        hit2 = geometry.clampToTable(hit2, t);

        BallPos hit = geometry.lineToWallIntersection(rA, geometry.mirror(rB, wall2, t), wall, t);
        if (hit==null || geometry.nearCorner(hit, t, 4.0)) return null;

        // 입사 dir( rA -> hit )을 w1에 대해 반사 → 실제 다음 벽 탐색
        double inx = hit.x() - rA.x(), iny = hit.y() - rA.y();
        double[] out1 = geometry.reflectDir(inx, iny, wall);
        Geometry.WallHit h2 = geometry.rayCastNext(hit, out1[0], out1[1], t);
        if (h2==null || !h2.wall.equals(wall2)) return null;
        BallPos hit2 = h2.p;

        double angle = geometry.angleDeg(rA, cue, hit);
        double thick = geometry.thicknessContinuous(angle);
        BallPos aim = geometry.aimWithThickness(cue, rA, hit, t.ballR(), thick);

        if (geometry.segmentHitsBall(cue, aim, opp, t.ballR())) return null;
        if (geometry.segmentHitsBall(rA, hit, opp, t.ballR())) return null;
        if (geometry.segmentHitsBall(hit, hit2, opp, t.ballR())) return null;
        if (geometry.segmentHitsBall(hit2, rB, opp, t.ballR())) return null;

        double kiss = kissRisk(cue, rA, hit) * 0.7;
        double oppTouch = 0.0;
        double pathLen = geometry.dist(cue, aim) + geometry.dist(rA, hit) + geometry.dist(hit, hit2) + geometry.dist(hit2, rB);
        String speed = speedFromPathLen(pathLen);

        String contact = contactStyle(cue, rA, hit);

        double lenScore = 1.0 / (1.0 + pathLen);
        double cushionPenalty = 0.0;
        double riskPenalty = 0.5 * kiss + 0.3 * oppTouch;
        double score = geometry.clamp(0.3 + 0.5 * lenScore + 0.2 * (1.0 - riskPenalty) - cushionPenalty, 0.0, 1.0);

        List<double[]> poly = List.of(
            new double[]{cue.x(), cue.y()},
            new double[]{aim.x(), aim.y()},
            new double[]{hit.x(), hit.y()},
            new double[]{hit2.x(), hit2.y()},
            new double[]{rB.x(), rB.y()}
        );

        Tip tip = tipFor(contact, List.of(wall, wall2));

        return new Plan(
            "twoC_" + wall + "_" + wall2,
            List.of("red" + order[0], "red" + order[1]),
            thick,
            tip,
            speed,
            contact,
            List.of(wall, wall2),
            aim,
            poly,
            new Risk(kiss, oppTouch),
            score,
            "투쿠션(" + wall + ", " + wall2 + ")"
        );
    }

    private Plan threeCushionPlan(BallPos cue, BallPos rA, BallPos rB, BallPos opp,
                                  TableSpec t, int[] order, String wall, String wall2, String wall3) {
//        BallPos m3 = geometry.mirror(rB, wall3, t);
//        BallPos m23 = geometry.mirror(m3, wall2, t);
//        BallPos m123 = geometry.mirror(m23, wall, t);
//        BallPos hit = geometry.lineToWallIntersection(rA, m123, wall, t);
//        if (hit == null) return null;
//        hit = geometry.clampToTable(hit, t);
//
//        double[] d1 = geometry.reflectDir(m23.x() - hit.x(), m23.y() - hit.y(), wall);
//        BallPos hit2 = geometry.nextWallHit(hit, d1[0], d1[1], wall2, t);
//        if (hit2 == null) return null;
//        hit2 = geometry.clampToTable(hit2, t);
//
//        double[] d2 = geometry.reflectDir(m3.x() - hit2.x(), m3.y() - hit2.y(), wall2);
//        BallPos hit3 = geometry.nextWallHit(hit2, d2[0], d2[1], wall3, t);
//        if (hit3 == null) return null;
//        hit3 = geometry.clampToTable(hit3, t);
        BallPos hit = geometry.lineToWallIntersection(rA, geometry.mirror( geometry.mirror(rB, wall3, t), wall2, t), wall, t);
        if (hit==null || geometry.nearCorner(hit, t, 4.0)) return null;

        // 다음
        double in1x = hit.x()-rA.x(), in1y = hit.y()-rA.y();
        double[] out1 = geometry.reflectDir(in1x, in1y, wall);
        Geometry.WallHit h2 = geometry.rayCastNext(hit, out1[0], out1[1], t);
        if (h2==null || !h2.wall.equals(wall2)) return null;
        double in2x = h2.p.x()-hit.x(), in2y = h2.p.y()-hit.y();
        double[] out2 = geometry.reflectDir(in2x, in2y, wall2);
        Geometry.WallHit h3 = geometry.rayCastNext(h2.p, out2[0], out2[1], t);
        if (h3==null || !h3.wall.equals(wall3)) return null;
        BallPos hit2 = h2.p, hit3 = h3.p;

        double angle = geometry.angleDeg(rA, cue, hit);
        double thick = geometry.thicknessContinuous(angle);
        BallPos aim = geometry.aimWithThickness(cue, rA, hit, t.ballR(), thick);

        if (geometry.segmentHitsBall(cue, aim, opp, t.ballR())) return null;
        if (geometry.segmentHitsBall(rA, hit, opp, t.ballR())) return null;
        if (geometry.segmentHitsBall(hit, hit2, opp, t.ballR())) return null;
        if (geometry.segmentHitsBall(hit2, hit3, opp, t.ballR())) return null;
        if (geometry.segmentHitsBall(hit3, rB, opp, t.ballR())) return null;

        double kiss = kissRisk(cue, rA, hit) * 0.6;
        double oppTouch = 0.0;
        double pathLen = geometry.dist(cue, aim) + geometry.dist(rA, hit) + geometry.dist(hit, hit2) + geometry.dist(hit2, hit3) + geometry.dist(hit3, rB);
        String speed = speedFromPathLen(pathLen);
        String contact = contactStyle(cue, rA, hit);

        double lenScore = 1.0 / (1.0 + pathLen);
        double cushionPenalty = 0.0;
        double riskPenalty = 0.5 * kiss + 0.3 * oppTouch;
        double score = geometry.clamp(0.35 + 0.45 * lenScore + 0.2 * (1.0 - riskPenalty) - cushionPenalty, 0.0, 1.0);

        List<double[]> poly = List.of(
            new double[]{cue.x(), cue.y()},
            new double[]{aim.x(), aim.y()},
            new double[]{hit.x(), hit.y()},
            new double[]{hit2.x(), hit2.y()},
            new double[]{hit3.x(), hit3.y()},
            new double[]{rB.x(), rB.y()}
        );

        Tip tip = tipFor(contact, List.of(wall, wall2, wall3));

        return new Plan(
            "threeC_" + wall + "_" + wall2 + "_" + wall3,
            List.of("red" + order[0], "red" + order[1]),
            thick,
            tip,
            speed,
            contact,
            List.of(wall, wall2, wall3),
            aim,
            poly,
            new Risk(kiss, oppTouch),
            score,
            "쓰리쿠션(" + wall + ", " + wall2 + ", " + wall3 + ")"
        );
    }

    private double kissRisk(BallPos cue, BallPos rA, BallPos next) {
        double ang = geometry.angleDeg(rA, cue, next);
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

    private Tip tipFor(String contact, List<String> walls) {
        String v = ("끌어치기".equals(contact) || "draw".equalsIgnoreCase(contact)) ? "bottom" : "top";
        String h = "none";
        boolean left = walls.contains("left");
        boolean right= walls.contains("right");
        if (left && !right)   h = "left";
        else if (right && !left) h = "right";
        return new Tip(v, h);
    }
}
