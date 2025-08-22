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

    public double leftX(TableSpec t) { return t.ballR(); }
    public double rightX(TableSpec t) { return t.w() - t.ballR(); }
    public double bottomY(TableSpec t) { return t.ballR(); }
    public double topY(TableSpec t) { return t.h() - t.ballR(); }

    // 속도 문자열을 수치로 (쿠션 보정용 간단 근사)
    public double speedCode(String speed){
        switch (speed){
            case "hard": return 1.0;
            case "medium": return 0.5;
            default: return 0.2; // soft
        }
    }

    // 단위벡터
    public double[] unit(double x, double y){
        double n = Math.hypot(x,y); if (n<1e-9) return new double[]{0,0};
        return new double[]{x/n, y/n};
    }

    // 벡터를 각도로
    public double toDeg(double x, double y){
        return Math.toDegrees(Math.atan2(y, x));
    }

    // 각도를 벡터로
    public double[] fromDeg(double deg){
        double r = Math.toRadians(deg);
        return new double[]{Math.cos(r), Math.sin(r)};
    }

    // (dx,dy)의 테이블 벽에 대한 이상반사 결과의 각(deg)
    public double mirrorAngleDeg(double dx, double dy, String wall){
        double[] v = reflectDir(dx,dy,wall);
        return toDeg(v[0], v[1]);
    }

    // 사이드 부호 (+left, -right, none=0)
    public int sideSign(String h){
        if ("left".equalsIgnoreCase(h)) return +1;
        if ("right".equalsIgnoreCase(h)) return -1;
        return 0;
    }

    // 수직 팁을 구름비율로 근사 (top=+1, center=0, bottom=-1)
    public double rollRatio(String v){
        if ("top".equalsIgnoreCase(v)) return +1.0;
        if ("bottom".equalsIgnoreCase(v)) return -1.0;
        return 0.0;
    }

    /** 쿠션 반사(각도) 보정: PhysicsParams 반영 버전.
     * in: rA->hit 입사벡터
     * wall: 쿠션
     * tip: 수직/수평 팁
     * speedCode: 0.2/0.5/1.0 근사
     * incidenceDeg: 입사각(법선 기준 0~90)
     * return: 보정 반영 후 "단위 진행 벡터"
     */
    public double[] reflectWithParams(double inx, double iny, String wall,
                                      String tipV, String tipH,
                                      double speedCode,
                                      double incidenceDeg,
                                      com.spring.billiardsserver.domain.PhysicsParams P){
        // 이상반사 각
        double baseDeg = mirrorAngleDeg(inx, iny, wall);
        // 보정항
        double fInc = 1.0 + P.getKInc() * incidenceDeg; // 입사각 영향
        double dSide = P.getKSide() * sideSign(tipH) * fInc; // 사이드
        double dSpeed= P.getKSpeed() * speedCode;
        double dRoll = P.getKRoll()  * rollRatio(tipV);
        double deg = baseDeg + P.getK0() + dSide + dSpeed + dRoll;
        return fromDeg(deg);
    }

    public boolean nearCorner(BallPos p, TableSpec t, double k) {
        double lx = leftX(t), rx = rightX(t),
               by = bottomY(t), ty = topY(t);
        double[][] corners = {
            {lx, by}, {lx, ty},
            {rx, by}, {rx, ty}
        };
        double min = 1e9;
        for (double[] corner : corners) {
            double dx = p.x() - corner[0],
                   dy = p.y() - corner[1];
            min = Math.min(min, Math.hypot(dx, dy));
        }
        return min < k * t.ballR();
    }

    public double angleBetween(double ax, double ay, double bx, double by){
        double na = Math.hypot(ax, ay), nb = Math.hypot(bx, by);
        if (na < 1e-9 || nb < 1e-9) return 0;
        double c = clamp((ax*bx + ay*by)/(na*nb), -1.0, 1.0);
        return Math.toDegrees(Math.acos(c));
    }
    public double crossZ(double ax, double ay, double bx, double by){
        return ax*by - ay*bx; // +면 bx가 ax를 반시계로
    }
    public double[] rotateDeg(double dx, double dy, double deg){
        double r = Math.toRadians(deg), cs = Math.cos(r), sn = Math.sin(r);
        return new double[]{ dx*cs - dy*sn, dx*sn + dy*cs };
    }

    /** 벽 입사각(법선과의 각도) 0~90° */
    public double incidenceDegToWall(double inx, double iny, String wall){
        double nx=0, ny=0; // wall normal (테이블 안쪽을 +)
        switch(wall){
            case "left": nx=+1; ny=0; break;
            case "right": nx=-1; ny=0; break;
            case "bottom": nx=0; ny=+1; break;
            case "top": nx=0; ny=-1; break;
        }
        double cos = clamp((inx*nx + iny*ny) / Math.max(1e-9, Math.hypot(inx,iny)), -1, 1);
        return Math.toDegrees(Math.acos(cos));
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
        double dx=x2-x1, dy=y2-y1;
        double tParam, xi, yi;
        switch(wall){
            case "left":
                if (Math.abs(dx)<1e-9) return null;
                tParam=(leftX(t)-x1)/dx; if (tParam<=1e-8) return null;
                yi=y1+tParam*dy; if (yi<bottomY(t) || yi>topY(t)) return null;
                return new BallPos(leftX(t), yi);
            case "right":
                if (Math.abs(dx)<1e-9) return null;
                tParam=(rightX(t)-x1)/dx; if (tParam<=1e-8) return null;
                yi=y1+tParam*dy; if (yi<bottomY(t) || yi>topY(t)) return null;
                return new BallPos(rightX(t), yi);
            case "bottom":
                if (Math.abs(dy)<1e-9) return null;
                tParam=(bottomY(t)-y1)/dy; if (tParam<=1e-8) return null;
                xi=x1+tParam*dx; if (xi<leftX(t) || xi>rightX(t)) return null;
                return new BallPos(xi, bottomY(t));
            case "top":
                if (Math.abs(dy)<1e-9) return null;
                tParam=(topY(t)-y1)/dy; if (tParam<=1e-8) return null;
                xi=x1+tParam*dx; if (xi<leftX(t) || xi>rightX(t)) return null;
                return new BallPos(xi, topY(t));
            default: return null;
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

    public static class WallHit {
        public final String wall; public final BallPos p;
        public WallHit(String w, BallPos p){ this.wall=w; this.p=p; }
    }

    /** start에서 (dx,dy) 방향으로 가장 먼저 맞는 벽 탐색(중심레일 기준). */
    public WallHit rayCastNext(BallPos start, double dx, double dy, TableSpec t){
        double INF=1e18, best=INF; BallPos bestP=null; String bestW=null;
        if (Math.abs(dx)>1e-9){
            double tp=(leftX(t)-start.x())/dx;    if (tp>1e-8){ double y=start.y()+tp*dy; if (y>=bottomY(t)&&y<=topY(t)){ if (tp<best){ best=tp; bestP=new BallPos(leftX(t),y); bestW="left"; }}}
            tp=(rightX(t)-start.x())/dx;          if (tp>1e-8){ double y=start.y()+tp*dy; if (y>=bottomY(t)&&y<=topY(t)){ if (tp<best){ best=tp; bestP=new BallPos(rightX(t),y); bestW="right"; }}}
        }
        if (Math.abs(dy)>1e-9){
            double tp=(bottomY(t)-start.y())/dy;  if (tp>1e-8){ double x=start.x()+tp*dx; if (x>=leftX(t)&&x<=rightX(t)){ if (tp<best){ best=tp; bestP=new BallPos(x,bottomY(t)); bestW="bottom"; }}}
            tp=(topY(t)-start.y())/dy;            if (tp>1e-8){ double x=start.x()+tp*dx; if (x>=leftX(t)&&x<=rightX(t)){ if (tp<best){ best=tp; bestP=new BallPos(x,topY(t)); bestW="top"; }}}
        }
        if (bestP==null) return null;
        if (nearCorner(bestP, t, 4.0)) return null; // 코너 4R 이내는 제거
        return new WallHit(bestW, bestP);
    }

    public double thicknessContinuous(double angleDeg) {
        double s = Math.sin(Math.toRadians(angleDeg));
        double t = 1.0 - s;
        return clamp(t, 0.18, 0.92);
    }
}
