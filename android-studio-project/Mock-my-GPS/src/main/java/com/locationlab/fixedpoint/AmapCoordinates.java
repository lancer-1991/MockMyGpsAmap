package com.locationlab.fixedpoint;

import android.content.Context;
import com.amap.api.maps.CoordinateConverter;
import com.amap.api.maps.model.LatLng;

final class AmapCoordinates {
    private final CoordinateConverter converter;
    AmapCoordinates(Context context) { converter=new CoordinateConverter(context).from(CoordinateConverter.CoordType.GPS); }
    MockEngine.Point forward(MockEngine.Point gps) {
        LatLng result=converter.coord(new LatLng(gps.latitude,gps.longitude)).convert();
        if(result==null)throw new IllegalStateException("高德坐标转换尚未就绪");
        return new MockEngine.Point(result.latitude,result.longitude,gps.accuracy);
    }
    LatLng toMap(MockEngine.Point gps) {
        MockEngine.Point point=forward(gps);
        return new LatLng(point.latitude,point.longitude);
    }
    CoordinateSolver.Result toGps(LatLng mapPoint)throws Exception {
        return CoordinateSolver.inverse(new MockEngine.Point(mapPoint.latitude,mapPoint.longitude,8),this::forward);
    }
    double verify()throws Exception {
        double max=0;
        double[][] points={{39.908823,116.397470},{31.2304,121.4737},{23.1291,113.2644},{51.5074,-0.1278}};
        for(int i=0;i<points.length;i++) {
            MockEngine.Point original=new MockEngine.Point(points[i][0],points[i][1],8);
            MockEngine.Point projected=forward(original);
            if(i==0 && CoordinateSolver.distanceMeters(original,projected)<10)throw new IllegalStateException("高德坐标转换未生效，请重新加载地图");
            CoordinateSolver.Result inverse=CoordinateSolver.inverse(projected,this::forward);
            double error=CoordinateSolver.distanceMeters(original,inverse.gps);
            if(error>0.5)throw new IllegalStateException("地图坐标往返校验未通过");
            max=Math.max(max,error);
        }
        return max;
    }
}
