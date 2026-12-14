package com.locationlab.fixedpoint;

import com.amap.api.services.core.AMapException;
import com.amap.api.services.core.LatLonPoint;
import com.amap.api.services.core.PoiItemV2;
import com.amap.api.services.geocoder.GeocodeAddress;
import com.locationlab.fixedpoint.AmapPlaceSearch.Place;

import java.util.Arrays;
import java.util.List;

public final class AmapPlaceSearchTest {
    public static void main(String[] args) {
        PoiItemV2 first = new PoiItemV2("1", new LatLonPoint(39.9, 116.4), " 人民公园 ", "东路1号");
        first.setProvinceName("北京市");
        first.setCityName("北京市");
        first.setAdName("东城区");
        PoiItemV2 second = new PoiItemV2("2", new LatLonPoint(30.2, 120.1), "人民公园", null);
        second.setProvinceName("浙江省");
        second.setCityName("杭州市");
        List<Place> matches = AmapPlaceSearch.fromPois(Arrays.asList(first, second));
        assert matches.size() == 2 && matches.get(0).title.equals(matches.get(1).title);
        assert matches.get(0).address.equals("北京市东城区 东路1号");
        assert matches.get(1).address.equals("浙江省杭州市");
        assert matches.get(0).latitude == 39.9 && matches.get(0).longitude == 116.4;

        assert AmapPlaceSearch.fromPois(Arrays.asList(null,
                new PoiItemV2("3", null, "无坐标", null),
                new PoiItemV2("4", new LatLonPoint(Double.NaN, 120), "无效", null),
                new PoiItemV2("5", new LatLonPoint(0, 0), "占位", null),
                new PoiItemV2("6", new LatLonPoint(120, 30), "越界", null),
                new PoiItemV2("7", new LatLonPoint(30, 120), "", null))).isEmpty();
        assert AmapPlaceSearch.fromPois(null).isEmpty() && AmapPlaceSearch.fromAddresses(null).isEmpty();

        GeocodeAddress address = new GeocodeAddress();
        address.setFormatAddress("杭州市西湖区");
        address.setLevel("区县");
        address.setLatLonPoint(new LatLonPoint(30.26, 120.13));
        matches = AmapPlaceSearch.fromAddresses(Arrays.asList(null, new GeocodeAddress(), address));
        assert matches.size() == 1 && matches.get(0).title.equals("杭州市西湖区")
                && matches.get(0).address.contains("区县") && matches.get(0).longitude == 120.13;
        assert AmapPlaceSearch.errorMessage(AMapException.CODE_AMAP_INVALID_USER_KEY).contains("授权");
        assert AmapPlaceSearch.errorMessage(AMapException.CODE_AMAP_DAILY_QUERY_OVER_LIMIT).contains("上限");
        System.out.println("PASS: 9 AMap search result and error checks");
    }
}
