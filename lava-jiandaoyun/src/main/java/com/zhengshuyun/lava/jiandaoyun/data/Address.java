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

/**
 * 简道云地址控件（{@code address}）的字段值。
 *
 * @param province 省、自治区或直辖市
 * @param city 市或地区
 * @param district 区或县
 * @param detail 详细地址
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record Address(
        @Nullable String province,
        @Nullable String city,
        @Nullable String district,
        @Nullable String detail
) {
}
