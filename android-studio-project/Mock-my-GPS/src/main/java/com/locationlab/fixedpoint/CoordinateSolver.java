package com.locationlab.fixedpoint;

/** Numerical inverse of the SDK's own GPS-to-map conversion; no copied offset formula. */
public final class CoordinateSolver {
    public interface Projection { MockEngine.Point forward(MockEngine.Point gps) throws Exception; }
    public static final class Result {
        public final MockEngine.Point gps;
        public final int iterations;
        public final double residualMeters;
        Result(MockEngine.Point gps,int iterations,double residualMeters) {
            this.gps=gps;this.iterations=iterations;this.residualMeters=residualMeters;
        }
    }
    public static Result inverse(MockEngine.Point target,Projection projection) throws Exception {
        MockEngine.Point guess=target;
        for(int i=0;i<16;i++) {
            MockEngine.Point mapped=projection.forward(guess);
            if(mapped==null) throw new IllegalStateException("地图坐标转换暂不可用");
            double residual=distanceMeters(target,mapped);
            if(residual<=0.3) return new Result(guess,i+1,residual);
            guess=new MockEngine.Point(guess.latitude-(mapped.latitude-target.latitude),
                guess.longitude-(mapped.longitude-target.longitude),target.accuracy);
        }
        throw new IllegalStateException("坐标转换未收敛，请重新选点");
    }
    public static double distanceMeters(MockEngine.Point a,MockEngine.Point b) {
        double lat1=Math.toRadians(a.latitude),lat2=Math.toRadians(b.latitude);
        double dLat=lat2-lat1,dLon=Math.toRadians(b.longitude-a.longitude);
        double h=Math.pow(Math.sin(dLat/2),2)+Math.cos(lat1)*Math.cos(lat2)*Math.pow(Math.sin(dLon/2),2);
        return 6371008.8*2*Math.asin(Math.sqrt(Math.min(1,Math.max(0,h))));
    }
}
