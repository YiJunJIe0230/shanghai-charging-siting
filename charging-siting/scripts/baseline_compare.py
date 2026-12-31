# -*- coding: utf-8 -*-
"""基线对比：验证 GBT 的 R2 是否只是“数据生成公式”的复现。

与 Spark 作业相同的目标（log(1+站点数)）和 8:2 比例（seed=225），
对比区均值、OLS 线性回归、sklearn GBT，结果写到 out/baseline_compare.json。
注意：此处用 sklearn 的随机划分，与 Spark randomSplit 的划分不完全相同，仅作强弱参照。
"""
import json
import os

import numpy as np
import pandas as pd
from sklearn.ensemble import GradientBoostingRegressor
from sklearn.linear_model import LinearRegression
from sklearn.metrics import mean_absolute_error, mean_squared_error, r2_score
from sklearn.model_selection import train_test_split

BASE = r"D:/bigdata/charging"
SEED = 225
FEATURES = [
    "population", "poi_residential", "poi_commercial", "poi_office", "poi_parking",
    "poi_transit", "poi_hospital", "poi_school", "poi_hotel",
    "road_density", "dist_center", "dist_district",
]


def main():
    grid = pd.read_csv(os.path.join(BASE, "data", "processed", "grid_features.csv"))
    stations = pd.read_csv(os.path.join(BASE, "data", "processed", "stations.csv"))
    cnt = stations.groupby("grid_id").size()
    grid["st"] = grid["grid_id"].map(cnt).fillna(0).astype(int)
    grid["log_pop"] = np.log1p(grid["population"])

    X = np.asarray(grid[["log_pop"] + FEATURES[1:]].to_numpy(dtype=float))
    y = np.asarray(np.log1p(grid["st"].to_numpy(dtype=float)))
    d = np.asarray(grid["district"].to_numpy(dtype=str))

    Xtr, Xte, ytr, yte, dtr, dte = train_test_split(X, y, d, test_size=0.2, random_state=SEED)

    # 1) 区均值：训练集分区的均值，未见过的区用全局均值
    dmean = pd.Series(ytr).groupby(dtr).mean()
    pred_mean = pd.Series(dte).map(dmean).fillna(ytr.mean()).values

    # 2) OLS
    pred_ols = LinearRegression().fit(Xtr, ytr).predict(Xte)

    # 3) sklearn GBT，参数与 Spark 作业对齐（80 棵树、深度 4、步长 0.1）
    gbt = GradientBoostingRegressor(n_estimators=80, max_depth=4, learning_rate=0.1, random_state=SEED)
    pred_gbt = gbt.fit(Xtr, ytr).predict(Xte)

    rows = []
    for name, pred in [("district_mean", pred_mean), ("ols", pred_ols), ("gbt_sklearn", pred_gbt)]:
        rows.append({
            "model": name,
            "r2": round(r2_score(yte, pred), 4),
            "rmse": round(mean_squared_error(yte, pred) ** 0.5, 4),
            "mae": round(mean_absolute_error(yte, pred), 4),
        })

    res = {
        "seed": SEED,
        "train_cnt": int(len(Xtr)),
        "test_cnt": int(len(Xte)),
        "label": "log(1+station_cnt)",
        "tests": rows,
        "spark_gbt_reference": {"r2": 0.7518, "rmse": 0.3634},
    }
    os.makedirs(os.path.join(BASE, "out"), exist_ok=True)
    with open(os.path.join(BASE, "out", "baseline_compare.json"), "w", encoding="utf-8") as f:
        json.dump(res, f, ensure_ascii=False, indent=2)
    for r in rows:
        print("{model:<14} R2={r2:<8} RMSE={rmse:<8} MAE={mae}".format(**r))


if __name__ == "__main__":
    main()
