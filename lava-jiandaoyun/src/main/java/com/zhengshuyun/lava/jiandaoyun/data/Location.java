/*
 * Copyright 2026 整数科技 (zhengshuyun.com)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.zhengshuyun.lava.jiandaoyun.data;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * 简道云定位控件（{@code location}）的字段值。
 *
 * @param province 省、自治区或直辖市
 * @param city 市或地区
 * @param district 区或县
 * @param detail 详细地址
 * @param lnglatXY 经纬度坐标，顺序为 {@code [经度, 纬度]}
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record Location(
        @Nullable String province,
        @Nullable String city,
        @Nullable String district,
        @Nullable String detail,
        @Nullable List<Double> lnglatXY
) {
    /**
     * 返回经度。
     *
     * @return 经度；坐标缺失时为 {@code null}
     */
    public @Nullable Double longitude() {
        return lnglatXY != null && !lnglatXY.isEmpty() ? lnglatXY.getFirst() : null;
    }

    /**
     * 返回纬度。
     *
     * @return 纬度；坐标缺失时为 {@code null}
     */
    public @Nullable Double latitude() {
        return lnglatXY != null && lnglatXY.size() > 1 ? lnglatXY.get(1) : null;
    }
}
