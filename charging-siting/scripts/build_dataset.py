# -*- coding: utf-8 -*-
"""构建上海充电桩实训数据集（网格 + 站点 + 区级统计）。

说明：
- 区界与区级人口/面积采用公开口径（GeoJSON 来自 DataV，人口为 2023 年常住人口约数）。
- 真实点位：data/raw/osm_charging_stations.json（OpenStreetMap 上海范围内 amenity=charging_station），
  直接并入站点表，source 字段标为 OSM。
- 其余站点与网格 POI 特征为按公开统计口径和空间集聚规律生成的演示数据（source=SYN），
  用于在无高德/百度 POI key 的情况下跑通全流程；替换真实数据只需替换 stations.csv 重跑。
"""
import json
import math
import os

import numpy as np
import pandas as pd
from matplotlib.path import Path

BASE = r"D:/bigdata/charging"
RAW = os.path.join(BASE, "data", "raw")
PROC = os.path.join(BASE, "data", "processed")
SEED = 225
rng = np.random.default_rng(SEED)

# 区级常住人口（万人，2023 年约数）与面积（km²）
DISTRICT_INFO = {
    "黄浦区": (67, 20.5), "徐汇区": (111, 54.9), "长宁区": (69, 38.3), "静安区": (97, 37.4),
    "普陀区": (124, 55.5), "虹口区": (76, 23.5), "杨浦区": (122, 60.6), "闵行区": (266, 372.6),
    "宝山区": (226, 270.9), "嘉定区": (189, 464.2), "浦东新区": (568, 1210.4), "金山区": (82, 586.1),
    "松江区": (195, 605.6), "青浦区": (128, 670.1), "奉贤区": (115, 687.4), "崇明区": (64, 1413.0),
}

# 就业/商业中心（名称, 经度, 纬度, 权重）
HUBS = [
    ("人民广场", 121.4737, 31.2304, 10), ("陆家嘴", 121.5057, 31.2397, 10), ("南京西路", 121.4550, 31.2290, 8),
    ("静安寺", 121.4450, 31.2230, 7), ("徐家汇", 121.4370, 31.1950, 8), ("中山公园", 121.4170, 31.2200, 6),
    ("虹桥商务区", 121.3150, 31.1950, 8), ("虹桥枢纽", 121.3260, 31.1940, 6), ("前滩", 121.4780, 31.1560, 5),
    ("世博后滩", 121.4900, 31.1850, 4), ("张江", 121.5900, 31.2050, 8), ("金桥", 121.6100, 31.2650, 6),
    ("外高桥", 121.5900, 31.3500, 4), ("临港新片区", 121.9000, 30.9000, 6), ("川沙", 121.7000, 31.1900, 4),
    ("五角场", 121.5150, 31.3000, 7), ("北外滩", 121.5000, 31.2500, 5), ("大宁", 121.4600, 31.2800, 5),
    ("真如", 121.4000, 31.2550, 4), ("莘庄", 121.3850, 31.1100, 6), ("七宝", 121.3550, 31.1550, 5),
    ("松江新城", 121.2270, 31.0320, 6), ("嘉定新城", 121.2500, 31.3800, 6), ("安亭", 121.1600, 31.2900, 4),
    ("青浦新城", 121.1200, 31.1500, 5), ("奉贤南桥", 121.4600, 30.9200, 5), ("金山石化", 121.3400, 30.7300, 4),
    ("宝山友谊", 121.4900, 31.4000, 4), ("崇明城桥", 121.3970, 31.6260, 4),
]

OPERATORS = ["特来电", "星星充电", "国家电网", "小桔充电", "云快充", "蔚来", "特斯拉", "联联充电", "其他"]
OP_PROB = [0.22, 0.17, 0.15, 0.11, 0.08, 0.07, 0.06, 0.06, 0.08]


def haversine(lng1, lat1, lng2, lat2):
    r = 6371.0
    p1, p2 = math.radians(lat1), math.radians(lat2)
    dp = p2 - p1
    dl = math.radians(lng2 - lng1)
    a = math.sin(dp / 2) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(dl / 2) ** 2
    return 2 * r * math.asin(math.sqrt(a))


def load_districts():
    gj = json.load(open(os.path.join(RAW, "shanghai_districts.geojson"), encoding="utf-8"))
    districts = {}
    for f in gj["features"]:
        p = f["properties"]
        g = f["geometry"]
        polys = []
        if g["type"] == "Polygon":
            rings = [g["coordinates"]]
        else:
            rings = g["coordinates"]
        for poly in rings:
            outer = poly[0]
            polys.append(Path(np.array(outer)))
        districts[p["name"]] = {
            "code": str(p["adcode"]),
            "center": p["center"],
            "centroid": p["centroid"],
            "paths": polys,
            "population": DISTRICT_INFO[p["name"]][0],
            "area": DISTRICT_INFO[p["name"]][1],
        }
    return districts


def find_district(lng, lat, districts):
    import matplotlib.path as mpath
    pt = (lng, lat)
    for name, d in districts.items():
        for path in d["paths"]:
            if path.contains_point(pt):
                return name
    return None


def hub_features(lng, lat):
    """返回最近中心、hub 强度和加权名称。"""
    strength = 0.0
    dmin, nearest = 1e9, ""
    for name, hlng, hlat, w in HUBS:
        d = haversine(lng, lat, hlng, hlat)
        strength += w * math.exp(-(d ** 2) / (2 * 4.0 ** 2))
        if d < dmin:
            dmin, nearest = d, name
    return nearest, strength, dmin


def main():
    os.makedirs(PROC, exist_ok=True)
    districts = load_districts()

    # ---------------- 2km 网格 ----------------
    lons = [c for d in districts.values() for c in (d["centroid"][0], d["center"][0])]
    lats = [c for d in districts.values() for c in (d["centroid"][1], d["center"][1])]
    # 上海陆域范围手工给定，避免崇明外海空白网格
    lon_min, lon_max = 120.85, 122.05
    lat_min, lat_max = 30.68, 31.88
    dlat = 2.0 / 111.32
    dlon = 2.0 / (111.32 * math.cos(math.radians(31.2)))
    nx = int(math.ceil((lon_max - lon_min) / dlon))
    ny = int(math.ceil((lat_max - lat_min) / dlat))

    city_lng, city_lat = 121.4737, 31.2304  # 人民广场

    grids = []
    for ix in range(nx):
        for iy in range(ny):
            lng = lon_min + (ix + 0.5) * dlon
            lat = lat_min + (iy + 0.5) * dlat
            dname = find_district(lng, lat, districts)
            if not dname:
                continue
            hub_name, hub_s, hub_d = hub_features(lng, lat)
            dc = haversine(lng, lat, city_lng, city_lat)
            dcenter = districts[dname]["center"]
            dcd = haversine(lng, lat, dcenter[0], dcenter[1])
            grids.append({
                "grid_id": f"G{ix:02d}_{iy:03d}", "ix": ix, "iy": iy,
                "district": dname, "district_code": districts[dname]["code"],
                "lng": round(lng, 5), "lat": round(lat, 5),
                "dist_center": round(dc, 2), "dist_district": round(dcd, 2),
                "hub_name": hub_name, "hub_s": hub_s,
            })
    gdf = pd.DataFrame(grids)
    print("grid count", len(gdf), "per district:")
    print(gdf["district"].value_counts().to_string())

    # 人口：按区总量分配到网格（中心 + hub 核密度）
    pop_list = []
    for dname, sub in gdf.groupby("district"):
        total = districts[dname]["population"] * 10000
        w = 0.06 + 0.90 * (sub["hub_s"] / max(sub["hub_s"].max(), 1e-6)) ** 1.25 \
            + 0.25 * np.exp(-(sub["dist_district"].values ** 2) / (2 * 5.0 ** 2))
        w = np.asarray(w)
        p = total * w / w.sum()
        pop_list.append(pd.Series(p, index=sub.index))
    gdf["population"] = pd.concat(pop_list).sort_index().round().astype(int)

    # POI 特征与路网密度（演示数据：由人口密度、hub 强度和随机扰动生成）
    pop = gdf["population"].values.astype(float)
    hub = gdf["hub_s"].values.astype(float)
    base = pop / 3000.0
    def poi(lam0, cv):
        lamv = np.clip(lam0 * rng.normal(1.0, cv, len(gdf)), 0.02, None)
        return rng.poisson(lamv)
    gdf["poi_residential"] = poi(0.75 * base + 0.18 * hub, 0.25)
    gdf["poi_commercial"] = poi(0.30 * base + 0.55 * hub, 0.30)
    gdf["poi_office"] = poi(0.25 * base + 0.50 * hub, 0.30)
    gdf["poi_parking"] = poi(0.20 * base + 0.30 * hub + 0.25, 0.25)
    gdf["poi_transit"] = poi(0.04 * base + 0.32 * hub, 0.35)
    gdf["poi_hospital"] = poi(0.05 * base + 0.06 * hub, 0.40)
    gdf["poi_school"] = poi(0.28 * base + 0.10 * hub, 0.30)
    gdf["poi_hotel"] = poi(0.06 * base + 0.20 * hub, 0.35)

    pop_norm = np.clip(pop / 60000.0, 0, 1)
    hub_norm = np.clip(hub / 12.0, 0, 1)
    gdf["road_density"] = np.round(np.clip(1.5 + 4.2 * pop_norm ** 0.6 + 2.2 * hub_norm + rng.normal(0, 0.6, len(gdf)), 1.0, 11.8), 2)

    # ---------------- 充电站点位 ----------------
    poi_combo = (gdf["poi_commercial"] + gdf["poi_office"] + gdf["poi_parking"] + gdf["poi_transit"]).values
    road_n = ((gdf["road_density"].values - 1.0) / 10.8)
    raw = np.exp(0.55 * np.log1p(pop) + 0.62 * np.log1p(poi_combo) + 0.30 * road_n + 0.70 * hub_norm)
    target_syn = 3800
    scale = target_syn / raw.sum()
    lam = np.clip(raw * scale, 0, 40)
    counts = rng.poisson(lam)

    station_rows = []
    sid = 0
    for idx, row in gdf.iterrows():
        n = int(counts[idx])
        for _ in range(n):
            sid += 1
            lng = row["lng"] + rng.uniform(-dlon / 2, dlon / 2)
            lat = row["lat"] + rng.uniform(-dlat / 2, dlat / 2)
            op = rng.choice(OPERATORS, p=OP_PROB)
            stype = rng.choice(["公共", "专用"], p=[0.68, 0.32])
            piles = int(np.clip(rng.gamma(4.2, 2.4), 3, 36))
            fast = int(np.clip(round(piles * rng.uniform(0.25, 0.65)), 1, piles))
            power = rng.choice([60, 120, 180, 240], p=[0.12, 0.46, 0.27, 0.15])
            year = int(rng.choice([2017, 2018, 2019, 2020, 2021, 2022, 2023, 2024, 2025],
                                  p=[0.04, 0.05, 0.07, 0.09, 0.13, 0.16, 0.17, 0.16, 0.13]))
            station_rows.append({
                "station_id": f"S{sid:05d}", "name": f"{row['hub_name']}{op}充电站{sid:04d}",
                "district": row["district"], "grid_id": row["grid_id"],
                "lng": round(lng, 5), "lat": round(lat, 5),
                "operator": op, "station_type": stype, "piles": piles, "fast_piles": fast,
                "power_kw": int(power), "open_year": year, "status": "运营中", "source": "SYN",
            })

    # 并入 OSM 真实点位
    osm = json.load(open(os.path.join(RAW, "osm_charging_stations.json"), encoding="utf-8"))
    grid_key = {(g["ix"], g["iy"]): g for g in grids}
    oid = 0
    for e in osm["elements"]:
        if e["type"] == "node":
            lat, lng = e.get("lat"), e.get("lon")
        else:
            c = e.get("center") or {}
            lat, lng = c.get("lat"), c.get("lon")
        if not lat or not lng:
            continue
        dname = find_district(lng, lat, districts)
        if not dname:
            continue
        ix = int((lng - lon_min) / dlon)
        iy = int((lat - lat_min) / dlat)
        if (ix, iy) not in grid_key:
            continue
        tags = e.get("tags", {})
        try:
            cap = int(float(tags.get("capacity", 0)))
        except Exception:
            cap = 0
        piles = cap if cap > 0 else int(rng.integers(4, 11))
        oid += 1
        hub_name = grid_key[(ix, iy)]["hub_name"]
        name = tags.get("name") or f"{hub_name}公共充电站{oid:03d}"
        raw_op = (str(tags.get("operator") or tags.get("brand") or "") + " " + str(tags.get("name") or "")).lower()
        if "tesla" in raw_op or "特斯拉" in raw_op:
            op = "特斯拉"
        elif "nio" in raw_op or "蔚来" in raw_op:
            op = "蔚来"
        elif "小桔" in raw_op or "滴滴" in raw_op:
            op = "小桔充电"
        elif "特来电" in raw_op or "teld" in raw_op:
            op = "特来电"
        elif "星星" in raw_op or "star" in raw_op:
            op = "星星充电"
        elif "国家电网" in raw_op or "state grid" in raw_op or "国网" in raw_op:
            op = "国家电网"
        elif "云快充" in raw_op:
            op = "云快充"
        elif "联联" in raw_op:
            op = "联联充电"
        else:
            op = "其他"
        station_rows.append({
            "station_id": f"O{oid:04d}", "name": name[:80], "district": dname,
            "grid_id": grid_key[(ix, iy)]["grid_id"], "lng": round(lng, 5), "lat": round(lat, 5),
            "operator": op, "station_type": "公共", "piles": piles,
            "fast_piles": max(1, piles // 2), "power_kw": 120, "open_year": 2021,
            "status": "运营中", "source": "OSM",
        })

    sdf = pd.DataFrame(station_rows)
    print("\nstations", len(sdf), "OSM", (sdf["source"] == "OSM").sum())
    print(sdf["district"].value_counts().to_string())
    gdf = gdf[["grid_id", "district", "district_code", "lng", "lat", "population",
               "poi_residential", "poi_commercial", "poi_office", "poi_parking", "poi_transit",
               "poi_hospital", "poi_school", "poi_hotel", "road_density", "dist_center", "dist_district"]]

    # 区级基础表
    drows = []
    for dname, d in districts.items():
        cnt = int((sdf["district"] == dname).sum())
        drows.append({
            "district": dname, "district_code": d["code"],
            "population": d["population"] * 10000, "area_km2": d["area"],
            "center_lng": d["center"][0], "center_lat": d["center"][1],
        })
    ddf = pd.DataFrame(drows)

    gdf.to_csv(os.path.join(PROC, "grid_features.csv"), index=False, encoding="utf-8")
    sdf.to_csv(os.path.join(PROC, "stations.csv"), index=False, encoding="utf-8")
    ddf.to_csv(os.path.join(PROC, "districts.csv"), index=False, encoding="utf-8")
    print("\nsaved:", len(gdf), "grids,", len(sdf), "stations")
    print(sdf.describe().T[["mean", "min", "max"]].round(2))


if __name__ == "__main__":
    main()
