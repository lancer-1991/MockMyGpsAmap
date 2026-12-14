package com.locationlab.fixedpoint;

import android.content.Context;

import com.amap.api.services.core.AMapException;
import com.amap.api.services.core.LatLonPoint;
import com.amap.api.services.core.PoiItemV2;
import com.amap.api.services.core.ServiceSettings;
import com.amap.api.services.geocoder.GeocodeAddress;
import com.amap.api.services.geocoder.GeocodeQuery;
import com.amap.api.services.geocoder.GeocodeSearch;
import com.amap.api.services.poisearch.PoiResultV2;
import com.amap.api.services.poisearch.PoiSearchV2;

import java.util.ArrayList;
import java.util.List;

final class AmapPlaceSearch {
    // AMap returns map coordinates. Only the picker converts the confirmed point to WGS84.
    static final class Place {
        final String title;
        final String address;
        final double latitude;
        final double longitude;

        Place(String title, String address, LatLonPoint point) {
            this.title = title;
            this.address = address;
            latitude = point.getLatitude();
            longitude = point.getLongitude();
        }
    }

    static List<Place> search(Context context, String keyword) throws AMapException {
        ServiceSettings.updatePrivacyShow(context, true, true);
        ServiceSettings.updatePrivacyAgree(context, true);
        ServiceSettings settings = ServiceSettings.getInstance();
        settings.setProtocol(ServiceSettings.HTTPS);
        settings.setConnectionTimeOut(8000);
        settings.setSoTimeOut(10000);

        PoiSearchV2.Query query = new PoiSearchV2.Query(keyword, "");
        query.setPageSize(20);
        PoiResultV2 result = new PoiSearchV2(context, query).searchPOI();
        if (result == null) throw new IllegalStateException("No POI response");
        List<Place> places = fromPois(result.getPois());
        if (!places.isEmpty() || Thread.currentThread().isInterrupted()) return places;

        // A street address or district may be geocodable even without a named POI.
        GeocodeSearch geocoder = new GeocodeSearch(context);
        return fromAddresses(geocoder.getFromLocationName(new GeocodeQuery(keyword, "")));
    }

    static List<Place> fromPois(List<PoiItemV2> items) {
        List<Place> places = new ArrayList<>();
        if (items == null) return places;
        for (PoiItemV2 item : items) {
            if (item == null || !valid(item.getLatLonPoint())) continue;
            String title = clean(item.getTitle());
            if (title.isEmpty()) continue;
            String city = clean(item.getCityName());
            String province = clean(item.getProvinceName());
            String region = (province.equals(city) ? "" : province) + city + clean(item.getAdName());
            String street = clean(item.getSnippet());
            String address = street.startsWith(region) ? street : (region + " " + street).trim();
            places.add(new Place(title, address, item.getLatLonPoint()));
        }
        return places;
    }

    static List<Place> fromAddresses(List<GeocodeAddress> addresses) {
        List<Place> places = new ArrayList<>();
        if (addresses == null) return places;
        for (GeocodeAddress address : addresses) {
            if (address == null || !valid(address.getLatLonPoint())) continue;
            String title = clean(address.getFormatAddress());
            if (title.isEmpty()) continue;
            String level = clean(address.getLevel());
            places.add(new Place(title, level.isEmpty() ? "地址匹配" : "地址匹配 · " + level,
                    address.getLatLonPoint()));
        }
        return places;
    }

    private static boolean valid(LatLonPoint point) {
        return point != null && Math.abs(point.getLatitude()) <= 90
                && Math.abs(point.getLongitude()) <= 180
                && (point.getLatitude() != 0 || point.getLongitude() != 0);
    }

    private static String clean(String value) {
        return value == null || "[]".equals(value) ? "" : value.trim();
    }

    static String errorMessage(int code) {
        switch (code) {
            case AMapException.CODE_AMAP_INSUFFICIENT_PRIVILEGES:
            case AMapException.CODE_AMAP_INVALID_USER_KEY:
            case AMapException.CODE_AMAP_USERKEY_PLAT_NOMATCH:
            case AMapException.CODE_AMAP_INVALID_USER_SCODE:
            case AMapException.CODE_AMAP_SIGNATURE_ERROR:
                return "高德搜索授权失败，请检查应用的搜索权限（" + code + "）";
            case AMapException.CODE_AMAP_DAILY_QUERY_OVER_LIMIT:
            case AMapException.CODE_AMAP_IP_QUERY_OVER_LIMIT:
                return "搜索次数已达上限，请稍后再试（" + code + "）";
            case AMapException.CODE_AMAP_CLIENT_OVER_KEYWORD_LEN_MAX_COUNT_EXCEPTION:
                return "搜索内容过长，请缩短地名后重试";
            default:
                return "搜索失败，请检查网络后重试（" + code + "）";
        }
    }
}
