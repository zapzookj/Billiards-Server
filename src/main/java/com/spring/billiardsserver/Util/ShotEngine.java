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
    private PhysicsParams phys = PhysicsParams.defaults();
    private static final List<String> WALLS = List.of("left", "right", "top", "bottom");
    // 몬테카를로 지터(현실 오차 근사)
    private static final double AIM_DEG_JITTER = 0.3;    // 에임 각도 ±0.3°
    private static final double SPEED_JITTER   = 0.05;   // 속도 ±5%
    private static final double TIP_JITTER     = 0.5;    // 수평팁 ±0.5(없으면 0), 수직은 모드 고정

    // 충돌 후 동시 추적 시간
    private static final double KISS_SIM_TIME = 0.8;     // seconds 근사
    private static final double STEP = 0.01;             // 테이블 단위 기준 0.01 ~ 0.02

    public static class SideSpec { String h; int amt; SideSpec(String h, int amt) {
        this.h = h;
        this.amt = amt;
    } }

    // 쿠션 상황에서 필요한 사이드팁 추정
    private SideSpec sideForCushion(String wall,
                                    double inx, double iny,       // 입사 벡터 (rA->hit 등)
                                    double out0x, double out0y,   // 순수 반사 후 진행 벡터
                                    double needx, double needy){  // 우리가 원하는 방향(다음 목표로 가는 벡터)
        double deltaDeg = geometry.angleBetween(out0x, out0y, needx, needy);
        if (deltaDeg < 1.0) return new SideSpec("none", 0);

        double sign = Math.signum(geometry.crossZ(out0x, out0y, needx, needy)); // +: left 필요 경향
        double inc = geometry.incidenceDegToWall(inx, iny, wall);               // 0~90
        double effPerTip = 3.0 + 0.08 * inc; // 입사각 클수록 보정효과↑ (경험식 3~10°/tip)
        int amount = (int)Math.round(Math.min(2.0, deltaDeg / effPerTip));

        String h = (amount>0) ? ((sign>=0) ? "left" : "right") : "none";
        return new SideSpec(h, amount);
    }

    // 다이렉트에서 얇은 커트인 경우 외사이드 권장
    private SideSpec sideForDirect(BallPos cue, BallPos rA, BallPos rB, double thickness){
        double ax = rA.x()-cue.x(), ay = rA.y()-cue.y();
        double bx = rB.x()-rA.x(), by = rB.y()-rA.y();
        double cutSign = Math.signum(geometry.crossZ(ax, ay, bx, by)); // +: 좌커트
        if (thickness <= 0.35){
            // 외사이드 = 커트 방향 반대
            String h = (cutSign > 0) ? "right" : (cutSign < 0 ? "left" : "none");
            return new SideSpec(h, "none".equals(h) ? 0 : 1);
        }
        return new SideSpec("none", 0);
    }

    public PlanResponseDto calculate(PlanRequestDto requestDto) {
        TableSpec t = requestDto.tableSpec() == null ? TableSpec.defaultSpec() : requestDto.tableSpec();

        BallPos cue = requestDto.balls().cue();
        BallPos opp = requestDto.balls().opp();
        List<BallPos> reds = requestDto.balls().reds();
        reds.sort(Comparator.comparingDouble(r -> geometry.dist(cue, r))); // 가까운 순서로 정렬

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
//        double angle = geometry.angleDeg(rA, cue, rB);
//        double thick = geometry.thicknessContinuous(angle);
//        double kiss = kissRisk(cue, rA, rB);
//        BallPos aim = geometry.aimWithThickness(cue, rA, rB, t.ballR(), thick);
//        double pathLen = geometry.dist(cue, aim) + geometry.dist(aim, rB);
//        String speed = speedFromPathLen(pathLen);
//        String contact = contactStyle(cue, rA, rB);
//
//        if (geometry.segmentHitsBall(cue, aim, opp, t.ballR()) || geometry.segmentHitsBall(aim, rB, opp, t.ballR())) {
//            return null;
//        }
//
//        List<double[]> poly = new ArrayList<>();
//        poly.add(new double[]{cue.x(), cue.y()});
//        poly.add(new double[]{aim.x(), aim.y()});
//        poly.add(new double[]{rB.x(), rB.y()});
//
//        double distScore = 1.0 / (1.0 + geometry.dist(aim, rB)); // 첫 접촉 후 두 번째까지 짧을수록 유리
//        double cushionPenalty = 0.1; // 직접은 쿠션 0개이므로 무의미
//        double riskPenalty = kiss * 0.5; // 필요에 따라 가중치 튜닝
//        double score = geometry.clamp(0.2 + 0.6 * distScore + 0.2 * (1.0 - riskPenalty) - cushionPenalty, 0.0, 1.0);
//
//        SideSpec side = sideForDirect(cue, rA, rB, thick);
//        double legAfter = geometry.dist(aim, rB);
//        Tip vtip = verticalTip(contact, legAfter, 0, kiss, thick);
//        Tip tip = new Tip(vtip.v(), side.h);
//
//        return new Plan(
//            "direct",
//            List.of("red" + order[0], "red" + order[1]),
//            thick,
//            tip,
//            speed,
//            contact,
//            List.of(),
//            aim,
//            poly,
//            new Risk(kiss, 0.0),
//            score,
//            "direct 공략"
//        );
        // 원하는 출구 방향: rA -> rB
        double wx = rB.x()-rA.x(), wy=rB.y()-rA.y();
        ImpactChoice ic = solveImpactForDirection(cue, rA, wx, wy);
        double thick = geometry.clamp(ic.thickness, 0.20, 0.90);

        // 에임 포인트(두께 반영)
        BallPos aim = geometry.aimWithThickness(cue, rA, rB, t.ballR(), thick);

        // 간섭 제거
        if (geometry.segmentHitsBall(cue, aim, opp, t.ballR())) return null;
        if (geometry.segmentHitsBall(aim, rB, opp, t.ballR())) return null;

        // polyLine 구성
        List<double[]> poly = new ArrayList<>();
        poly.add(new double[]{cue.x(), cue.y()});
        poly.add(new double[]{aim.x(), aim.y()});
        poly.add(new double[]{rB.x(), rB.y()});

        // 출구 방향 단위벡터(간단)
        double[] inU = geometry.unit(rA.x()-cue.x(), rA.y()-cue.y());
        double[] outU= geometry.unit(wx, wy);
        // 1적구(적구) 진행방향(간단 근사: 접선 방향)
        double[] objU= new double[]{-inU[1], +inU[0]};

        // 키스 위험 (동시 추적 근사)
        double kiss = kissRiskSim(cue, rA, outU, objU, 1.0);

        // 속도/컨택트/팁
        String speed = "soft"; // direct 얇게면 보통 작은/중간
        double legAfter = geometry.dist(aim, rB);
        Tip vtip = verticalTip(ic.contact, legAfter, 0, kiss, thick);
        // 얇은 커트면 외사이드 1팁 권고
        String side = (thick<=0.35) ? ( geometry.crossZ(rA.x()-cue.x(), rA.y()-cue.y(), rB.x()-rA.x(), rB.y()-rA.y())>0 ? "right":"left") : "none";
        Tip tip = new Tip(vtip.v(), side);

        // 성공률 (이전 휴리스틱 점수 제거)
        double succProb = monteCarloSuccess(
            new Plan("direct", List.of("red"+order[0],"red"+order[1]), thick, tip, speed, ic.contact, List.of(), aim, poly, new Risk(kiss, 0.0), 0.0, "direct"),
            cue, rA, rB
        );

        // 단순성 보너스(가까운 적구 먼저면 +0.05)
        double simplicity = 0.0;
        double dA = geometry.dist(cue, rA), dB = geometry.dist(cue, rB);
        if (dA < dB) simplicity += 0.05;

        double score = geometry.clamp(succProb + simplicity - 0.15*kiss, 0.0, 1.0);

        return new Plan(
            "direct",
            List.of("red" + order[0], "red" + order[1]),
            thick,
            tip,
            speed,
            ic.contact,
            List.of(),
            aim,
            poly,
            new Risk(kiss, 0.0),
            score,
            "direct(역산 두께, 단순성 보정)"
        );
    }

    private Plan oneCushionPlan(BallPos cue, BallPos rA, BallPos rB, BallPos opp, TableSpec t, int[] order, String wall) {
        // 미러링으로 히트 포인트 추정
        BallPos mirrored = geometry.mirror(rB, wall, t);

        BallPos hit = geometry.lineToWallIntersection(rA, mirrored, wall, t);
        if (hit == null) return null;
        hit = geometry.clampToTable(hit, t);

        if (geometry.nearCorner(hit, t, 4.0)) return null;

//        // 두께 추정
//        double angle = geometry.angleDeg(rA, cue, hit);
//        double thick = geometry.thicknessContinuous(angle);
//        // 첫 공 에임 포인트
//        BallPos aim = geometry.aimWithThickness(cue, rA, hit, t.ballR(), thick);
        double wx = hit.x()-rA.x(), wy=hit.y()-rA.y();
        ImpactChoice ic = solveImpactForDirection(cue, rA, wx, wy);
        double thick = geometry.clamp(ic.thickness, 0.20, 0.90);
        BallPos aim  = geometry.aimWithThickness(cue, rA, hit, t.ballR(), thick);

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



        List<double[]> poly = createPoly(cue, aim, hit, rB);

        // 팁(당점) 추천
        double inx = hit.x() - rA.x(), iny = hit.y() - rA.y();
        double incidenceDeg = geometry.incidenceDegToWall(inx, iny, wall);
        double[] out0 = geometry.reflectWithParams(
            inx, iny, wall,
            ic.tip.v(), /*수직팁*/ "none", // 수평팁은 후술 sideForCushion로 설정
            geometry.speedCode(speed), incidenceDeg, phys
        );
        double needx = rB.x() - hit.x(), needy = rB.y() - hit.y();
        SideSpec side = sideForCushion(wall, inx, iny, out0[0], out0[1], needx, needy);
        double legAfter = geometry.dist(hit, rB);
        Tip vtip = verticalTip(contact, legAfter, 1, kiss, thick);
        Tip tip = new Tip(vtip.v(), side.h);

        double succProb = monteCarloSuccess(
            new Plan("...", List.of("red"+order[0],"red"+order[1]), thick, tip, speed, ic.contact,
                List.of(wall), aim, poly, new Risk(kiss, 0.0), 0.0, "notes"),
            cue, rA, rB
        );
        double score = geometry.clamp(succProb - 0.15*kiss, 0.0, 1.0);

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

//        double angle = geometry.angleDeg(rA, cue, hit);
//        double thick = geometry.thicknessContinuous(angle);
//        BallPos aim = geometry.aimWithThickness(cue, rA, hit, t.ballR(), thick);
        double wx = hit.x()-rA.x(), wy=hit.y()-rA.y();
        ImpactChoice ic = solveImpactForDirection(cue, rA, wx, wy);
        double thick = geometry.clamp(ic.thickness, 0.20, 0.90);
        BallPos aim  = geometry.aimWithThickness(cue, rA, hit, t.ballR(), thick);

        if (geometry.segmentHitsBall(cue, aim, opp, t.ballR())) return null;
        if (geometry.segmentHitsBall(rA, hit, opp, t.ballR())) return null;
        if (geometry.segmentHitsBall(hit, hit2, opp, t.ballR())) return null;
        if (geometry.segmentHitsBall(hit2, rB, opp, t.ballR())) return null;

        double kiss = kissRisk(cue, rA, hit) * 0.7;
        double oppTouch = 0.0;
        double pathLen = geometry.dist(cue, aim) + geometry.dist(rA, hit) + geometry.dist(hit, hit2) + geometry.dist(hit2, rB);
        String speed = speedFromPathLen(pathLen);

        String contact = contactStyle(cue, rA, hit);

        List<double[]> poly = List.of(
            new double[]{cue.x(), cue.y()},
            new double[]{aim.x(), aim.y()},
            new double[]{hit.x(), hit.y()},
            new double[]{hit2.x(), hit2.y()},
            new double[]{rB.x(), rB.y()}
        );

        // 팁(당점) 추천
        double needx = hit2.x() - hit.x(), needy = hit2.y() - hit.y();
        SideSpec side = sideForCushion(wall, inx, iny, out1[0], out1[1], needx, needy);
        double legAfter = geometry.dist(hit2, rB);
        Tip vtip = verticalTip(contact, legAfter, 2, kiss, thick);
        Tip tip = new Tip(vtip.v(), side.h);

        double succProb = monteCarloSuccess(
            new Plan("...", List.of("red"+order[0],"red"+order[1]), thick, tip, speed, ic.contact,
                List.of(wall, wall2), aim, poly, new Risk(kiss, 0.0), 0.0, "notes"),
            cue, rA, rB
        );
        double score = geometry.clamp(succProb - 0.15*kiss, 0.0, 1.0);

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

//        double angle = geometry.angleDeg(rA, cue, hit);
//        double thick = geometry.thicknessContinuous(angle);
//        BallPos aim = geometry.aimWithThickness(cue, rA, hit, t.ballR(), thick);
        double wx = hit.x()-rA.x(), wy=hit.y()-rA.y();
        ImpactChoice ic = solveImpactForDirection(cue, rA, wx, wy);
        double thick = geometry.clamp(ic.thickness, 0.20, 0.90);
        BallPos aim  = geometry.aimWithThickness(cue, rA, hit, t.ballR(), thick);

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

        // 팁(당점) 추천
        double needx = hit2.x() - hit.x(), needy = hit2.y() - hit.y();
        SideSpec side = sideForCushion(wall, in1x, in1y, out1[0], out1[1], needx, needy);
        double legAfter = geometry.dist(hit3, rB);
        Tip vtip = verticalTip(contact, legAfter, 3, kiss, thick);
        Tip tip = new Tip(vtip.v(), side.h);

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
        if (Math.abs(cos) <= 0.15) return "중단";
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

    private Tip chooseSideForCushion(String contact, String wall,
                                     double inx, double iny, // rA/hit... -> hit/next 로 들어오는 "입사" 방향
                                     double out0x, double out0y, // 순수 반사 후 진행 벡터
                                     double needx, double needy) // 우리가 향하고 싶은 벡터
    {
        double deltaDeg = geometry.angleBetween(out0x, out0y, needx, needy); // 0..180
        if (deltaDeg < 1.0) {
            return tipFor(contact, List.of(wall)); // 거의 보정 불필요
        }

        double sign = Math.signum(geometry.crossZ(out0x, out0y, needx, needy)); // +: 반시계로 더 틀어야 함

        // 입사각 작을수록(비스듬) 사이드 효과↑
        double inc = geometry.incidenceDegToWall(inx, iny, wall);   // 0(정면)~90(살짝 긁기)
        double effPerTip = 3.0 + 0.08*inc; // 경험식: 3°~10°/tip 정도
        int amount = (int)Math.round( Math.min(2.0, deltaDeg / effPerTip) );

        String h = "none";
        if (amount > 0){
            // 좌/우 판정: 화면 y↑ 좌표계에서 crossZ 부호가 +면 반시계 회전 필요 → 'left'를 주면 반사 이후 궤도가 커지는 쪽으로 보정되는 경향
            h = (sign >= 0) ? "left" : "right";
        }
        return new Tip( // 수직은 contact에서 파생, 여기선 h/amount만 결
            ("끌어치기".equals(contact) || "draw".equalsIgnoreCase(contact)) ? "bottom" : "top",
            h
        );
    }

    /** 다이렉트에서 얇은 커트 시 외사이드 권장 */
    private Tip chooseSideForDirect(String contact, BallPos cue, BallPos rA, BallPos rB, double thickness){
        // 커트 방향 판정
        double ax = rA.x() - cue.x(), ay = rA.y() - cue.y();
        double bx = rB.x() - rA.x(), by = rB.y() - rA.y();
        double cutSign = Math.signum(geometry.crossZ(ax, ay, bx, by)); // +면 좌커트(대략)
        String h = "none";

        if (thickness <= 0.35){
            // 외사이드 = 커트 방향 반대쪽
            h = (cutSign > 0) ? "right" : (cutSign < 0 ? "left" : "none");
        }
        return new Tip(
            ("끌어치기".equals(contact) || "draw".equalsIgnoreCase(contact)) ? "bottom" : "top",
            h
        );
    }

    private Tip verticalTip(String contact3, double legAfterRA, int cushions, double kiss, double thickness){
        // 기본: center 0팁
        String v = "center"; int vAmt = 0;

        if ("중단".equals(contact3)){
            // 다음 구간이 길거나 쿠션이 있으면 자연구름 필요 → top
            if (legAfterRA > 0.35 || cushions >= 1){
                v = "top"; vAmt = (cushions>=2 || legAfterRA>0.8) ? 2 : 1;
            } else if (kiss > 0.5){
                v = "bottom"; vAmt = 1;
            }
        } else if ("밀어치기".equals(contact3)){
            v = "top";
            vAmt = (cushions>=2 || legAfterRA>0.6) ? 2 : 1;
            // 아주 두껍고 짧으면 center도 허용
            if (thickness >= 0.65 && legAfterRA < 0.25){ v="center"; vAmt=0; }
        } else { // 끌어치기
            v = "bottom";
            vAmt = (kiss>0.5 || legAfterRA<0.25) ? 2 : 1;
            if (thickness <= 0.30 && legAfterRA > 0.5) vAmt = 1;
        }
        return new Tip(v, "none");
    }

    /** 간단 역산: rA에서 wantDir 방향으로 큐볼이 나가도록 thickness/tip/contact를 찾는다. */
    private ImpactChoice solveImpactForDirection(BallPos cue, BallPos rA, double wantX, double wantY){
        // 후보 수직팁(작게)
        Tip[] vTips = new Tip[]{
            new Tip("bottom","none"),
            new Tip("center","none"),
            new Tip("top","none")
        };
        String[] contacts = new String[]{"끌어치기","중단","밀어치기"};

        double[] wantU = geometry.unit(wantX, wantY);
        ImpactChoice best = null;

        // 1D 탐색 (thickness 0.2~0.9)
        for (String contact: contacts){
            double lo=0.20, hi=0.90;
            for (int it=0; it<12; it++){
                double t1 = lo + (hi-lo)*0.382, t2 = lo + (hi-lo)*0.618;
                double e1 = impactError(cue, rA, t1, contact, vTips, wantU);
                double e2 = impactError(cue, rA, t2, contact, vTips, wantU);
                if (e1 < e2) hi=t2; else lo=t1;
            }
            double t = 0.5*(lo+hi);

            // 최종 수직팁 선택
            Tip chosen = argminTip(cue, rA, t, contact, vTips, wantU);
            double err = impactError(cue, rA, t, contact, new Tip[]{chosen}, wantU);

            if (best==null || err<best.err){
                best = new ImpactChoice(t, chosen, contact, err);
            }
        }
        return best;
    }

    private static class ImpactChoice {
        final double thickness; final Tip tip; final String contact; final double err;
        ImpactChoice(double t, Tip tip, String contact, double err){
            this.thickness=t; this.tip=tip; this.contact=contact; this.err=err;
        }
    }

    /** 두께/팁/컨택트로 출구 벡터를 근사하고 wantU와 각도오차(deg)를 반환 */
    private double impactError(BallPos cue, BallPos rA, double thickness,
                               String contact, Tip[] vTips, double[] wantU){
        double worst = 999;
        for (Tip vt: vTips){
            // 간단 모델: contact 모드에 따른 출구각 근사
            // - 중단: 90° 법칙에 가깝게
            // - 밀어: 90°보다 크게(목표 방향 쪽), 끌어: 90°보다 작게
            // - 두께가 얇을수록 출구각은 wantDir 쪽으로 더 가까워지도록
            double base = 90.0;
            if ("밀어치기".equals(contact)) base += 15.0;
            else if ("끌어치기".equals(contact)) base -= 15.0;

            // 두께 영향(얇을수록 더 크게 보정)
            double thin = (0.5 - Math.abs(thickness-0.5)); // 0~0.5
            double adjust = thin * 20.0;                   // 최대 ±20도 근사
            double outDegFromIn = base + ("밀어치기".equals(contact) ? adjust : -adjust);

            // 입사벡터( cue->rA )
            double inx = rA.x()-cue.x(), iny=rA.y()-cue.y();
            double[] inU = geometry.unit(inx,iny);
            // 입사 기준 오른쪽으로 90° 회전한 벡터를 가정해 출구 방향 근사
            // (정교하진 않지만, 탐색용 err 비교에는 충분)
            double outX = -inU[1], outY = +inU[0];
            double[] outRot = geometry.rotateDeg(outX, outY, outDegFromIn-90.0); // 90을 기준으로 회전

            // 단순 throw 보정(두꺼울수록 몇 도 붙는다)
            double throwDeg = phys.getThrowDegAtThick() * Math.max(0, (thickness-0.5))*2.0;
            double[] out = geometry.rotateDeg(outRot[0], outRot[1], throwDeg);

            double angErr = geometry.angleBetween(out[0], out[1], wantU[0], wantU[1]);
            worst = Math.min(worst, angErr); // vTips 중 최소
        }
        return worst;
    }

    private Tip argminTip(BallPos cue, BallPos rA, double thickness, String contact, Tip[] vTips, double[] wantU){
        double best=999; Tip bestTip=vTips[0];
        for (Tip vt: vTips){
            double e = impactError(cue, rA, thickness, contact, new Tip[]{vt}, wantU);
            if (e<best){ best=e; bestTip=vt; }
        }
        // 수평팁은 direct에선 우선 none (얇은 커트면 외사이드 1팁 권고 정도는 directPlan에서 별도 보정)
        return new Tip(bestTip.v(), "none");
    }

    /** 충돌 이후 큐볼/1적구를 간단 추적하여 최근접거리 기반 키스 위험을 계산(0~1). */
    private double kissRiskSim(BallPos cue, BallPos rA, double[] cueOutU, double[] objOutU, double baseSpeed){
        // 아주 단순: STEP 단위로 진행, 반지름은 R, 최근접거리로 위험 산출
        double R = 0.0251; // 기본값 (테이블에 맞게)
        double t=0; double minD=999;
        double cueX=rA.x(), cueY=rA.y();
        double objX=rA.x(), objY=rA.y();
        double cueV = baseSpeed;         // 상대값
        double objV = baseSpeed * 0.6;   // 적구는 대체로 더 느리게

        while (t < KISS_SIM_TIME){
            cueX += cueOutU[0]*cueV*STEP;
            cueY += cueOutU[1]*cueV*STEP;
            objX += objOutU[0]*objV*STEP;
            objY += objOutU[1]*objV*STEP;
            double d = Math.hypot(cueX-objX, cueY-objY);
            minD = Math.min(minD, d);
            // 간단 감속
            cueV *= (1.0 - phys.getRollDecayPerUnit()*STEP);
            objV *= (1.0 - phys.getRollDecayPerUnit()*STEP);
            t += STEP;
        }
        double safe = (minD - 2.0*R) / (1.5*R); // 2R보다 얼마나 여유 있는지
        double risk = 1.0 - geometry.clamp(safe, 0.0, 1.0);
        return geometry.clamp(risk, 0.0, 1.0);
    }

    /** polyLine 기준으로 득점 성공을 근사 판단(마지막 점이 rB에 충분히 가깝다 등) */
    private boolean isScored(List<double[]> poly, BallPos rB){
        double[] last = poly.get(poly.size()-1);
        double d = Math.hypot(last[0]-rB.x(), last[1]-rB.y());
        return d <= 2.2 * 0.0251; // 2R 조금 여유
    }

    /** 간단 몬테카를로: 에임 각/속도/팁 지터 → 경로 재구성 → 성공여부 */
    private double monteCarloSuccess(Plan base, BallPos cue, BallPos rA, BallPos rB){
        int N = 40, succ=0;
        for (int i=0;i<N;i++){
            // 에임 각 ±0.3°, 속도 ±5% (간단히 poly pertubation: rA쪽 에임점만 회전/스케일)
            BallPos aim = base.aim();
            double vx = aim.x()-cue.x(), vy = aim.y()-cue.y();
            double angJit = (Math.random()*2-1) * AIM_DEG_JITTER;
            double[] rot = geometry.rotateDeg(vx, vy, angJit);
            double speedScale = 1.0 + (Math.random()*2-1)*SPEED_JITTER;

            BallPos aimJ = new BallPos(cue.x()+rot[0]*speedScale, cue.y()+rot[1]*speedScale);

            List<double[]> perturbed = new ArrayList<>();
            perturbed.add(new double[]{cue.x(), cue.y()});
            perturbed.add(new double[]{aimJ.x(), aimJ.y()});
            // 나머지 포인트는 원본대로 (간단 근사)
            for (int k=2;k<base.polyLine().size();k++){
                perturbed.add(base.polyLine().get(k));
            }
            if (isScored(perturbed, rB)) succ++;
        }
        return succ/(double)N;
    }

}
