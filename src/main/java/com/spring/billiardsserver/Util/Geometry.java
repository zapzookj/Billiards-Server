package com.spring.billiardsserver.Util;

import com.spring.billiardsserver.domain.BallPos;
import com.spring.billiardsserver.domain.TableSpec;
import org.springframework.stereotype.Component;

@Component
public class Geometry {

    // 유클리드 거리
    public double dist(BallPos a, BallPos b) {
        double dx = a.x() - b.x(), dy = a.y() - b.y();
        return Math.hypot(dx, dy);
    }

    // 각도 계산용
    public double dot(double ax, double ay, double bx, double by) {
        return ax * bx + ay * by;
    }

    // 정규화 계산용
    public double norm(double ax, double ay) {
        return Math.hypot(ax, ay);
    }

    // 좌표 / 점수 하드 바운딩
    public double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    public BallPos add(BallPos a, double vx, double vy) {
        return new BallPos(a.x() + vx, a.y() + vy);
    }

    public BallPos sub(BallPos a, BallPos b) {
        return new BallPos(a.x() - b.x(), a.y() - b.y());
    }

    // 첫 목적구를 맞출 때 큐볼 중심이 어디를 지나야 하는지 에임 포인트 계산
    // 현재 구현은 두께(t) 를 이 포인트 계산엔 반영하지 않고, 설명/가이드용 수치로만 제공
    // TODO: 두께 t를 반영해 접선 방향으로 lateral offset을 주는 방식으로 aim 보정
    public BallPos ghostAim(BallPos cue, BallPos target, double R) {
        double dx = target.x() - cue.x(), dy = target.y() - cue.y();
        double n = Math.hypot(dx, dy);
        if (n < 1e-9) n = 1e-9;
        double ux = dx/n, uy = dy/n;
        return new BallPos(target.x() - ux*2*R, target.y() - uy*2*R);
    }

    public BallPos aimWithThickness(BallPos cue, BallPos rA, BallPos towards, double R, double thickness) {
        // 기본 고스트볼
        BallPos base = ghostAim(cue, rA, R);

        // rA 기준 단위벡터(입사: cue->rA, 출사: rA->towards)
        double inX = cue.x() - rA.x(), inY = cue.y() - rA.y();
        double outX = towards.x() - rA.x(), outY = towards.y() - rA.y();
        double inN = Math.hypot(inX, inY); if (inN < 1e-9) inN = 1e-9;
        double outN = Math.hypot(outX, outY); if (outN < 1e-9) outN = 1e-9;
        inX /= inN;
        inY /= inN;
        outX /= outN;
        outY /= outN;

        // 입사 방향에 대한 좌/우 접선 벡터(수직)
        double tX = -inY, tY = inX;

        // 얇을수록 접선 방향 offset을 더 크게 (경험식)
        double k = (0.5 - Math.abs(thickness - 0.5)) * 0.8 * R; // 최대 ~0.4R
        // 출사 방향 기준으로 좌/우 선택: 입사->출사 (외적 부호)
        double cross = inX * outY - inY * outX;
        double sign = Math.signum(cross); // +면 한쪽, -면 반대쪽
        double oX = tX * k * sign, oY = tY * k * sign;

        return new BallPos(base.x() + oX, base.y() + oY);
    }

    // 쿠션 목표 계산
    // 두 번째 목적구를 해당 벽에 대해 거울 대칭하여 원쿠션 목표점을 계산
    public BallPos mirror(BallPos p, String wall, TableSpec t){
        return switch (wall){
            case "left" -> new BallPos(-p.x(), p.y());
            case "right" -> new BallPos(2*t.w() - p.x(), p.y());
            case "bottom" -> new BallPos(p.x(), -p.y());
            case "top" -> new BallPos(p.x(), 2*t.h() - p.y());
            default -> p;
        };
    }

    // 쿠션 히트 포인트 산출
    public BallPos lineToWallIntersection(BallPos from, BallPos to, String wall, TableSpec t){
        double x1=from.x(), y1=from.y(), x2=to.x(), y2=to.y();
        double dx = x2-x1, dy = y2-y1;
        double tParam;
        switch (wall){
            case "left":   // x=0
                if (Math.abs(dx) < 1e-9) return null;
                tParam = (0 - x1)/dx;
                return new BallPos(0, y1 + tParam*dy);
            case "right":  // x=W
                if (Math.abs(dx) < 1e-9) return null;
                tParam = (t.w() - x1)/dx;
                return new BallPos(t.w(), y1 + tParam*dy);
            case "bottom": // y=0
                if (Math.abs(dy) < 1e-9) return null;
                tParam = (0 - y1)/dy;
                return new BallPos(x1 + tParam*dx, 0);
            case "top":    // y=H
                if (Math.abs(dy) < 1e-9) return null;
                tParam = (t.h() - y1)/dy;
                return new BallPos(x1 + tParam*dx, t.h());
            default:
                return null;
        }
    }

    public BallPos nextWallHit(BallPos start, double dx, double dy, String wall, TableSpec t){
        BallPos to = new BallPos(start.x() + dx * 10, start.y() + dy * 10);
        return lineToWallIntersection(start, to, wall, t);
    }

    public double segmentPointMinDist(BallPos A, BallPos B, BallPos C){
        double ax=A.x(), ay=A.y(), bx=B.x(), by=B.y(), cx=C.x(), cy=C.y();
        double vx=bx-ax, vy=by-ay;
        double ux=cx-ax, uy=cy-ay;
        double vv = vx*vx+vy*vy;
        if (vv < 1e-9) return Math.hypot(ux,uy);
        double t = clamp((ux*vx + uy*vy)/vv, 0.0, 1.0);
        double px = ax + t*vx, py = ay + t*vy;
        return Math.hypot(cx-px, cy-py);
    }

    public boolean segmentHitsBall(BallPos A, BallPos B, BallPos C, double R){
        return segmentPointMinDist(A,B,C) <= R*1.05; // 충돌 또는 간섭으로 간주
    }

    // pivot에서 a, b 두 방향 사이의 각도
    public double angleDeg(BallPos pivot, BallPos a, BallPos b){
        double v1x=a.x()-pivot.x(), v1y=a.y()-pivot.y();
        double v2x=b.x()-pivot.x(), v2y=b.y()-pivot.y();
        double n1 = norm(v1x,v1y), n2 = norm(v2x,v2y);
        if (n1<1e-9 || n2<1e-9) return 0;
        double cos = clamp(dot(v1x,v1y,v2x,v2y)/(n1*n2), -1.0, 1.0);
        return Math.toDegrees(Math.acos(cos));
    }

    public double thicknessFromDeflection(double angleDeg){
        // 대략 매핑
        if (angleDeg >= 30) return 0.28;
        if (angleDeg >= 20) return 0.50;
        if (angleDeg >= 10) return 0.72;
        return 0.80;
    }

    public BallPos clampToTable(BallPos p, TableSpec t){
        double eps=1e-6;
        double x = clamp(p.x(), eps, t.w()-eps);
        double y = clamp(p.y(), eps, t.h()-eps);
        return new BallPos(x,y);
    }

    public double[] reflectDir(double dx, double dy, String wall) {
        return switch (wall){
            case "left","right" -> new double[]{-dx, dy};
            case "top","bottom" -> new double[]{dx, -dy};
            default -> new double[]{dx, dy};
        };
    }
}
