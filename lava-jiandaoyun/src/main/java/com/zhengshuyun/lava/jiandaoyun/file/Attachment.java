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

package com.zhengshuyun.lava.jiandaoyun.file;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.jspecify.annotations.Nullable;

import java.time.Instant;

/**
 * 简道云附件、图片或手写签名字段的文件项。
 *
 * <p>数据查询与事件推送中的附件、图片及手写签名控件均返回该结构；{@code url} 为简道云签发的临时下载链接，
 * 通常具有 15 天有效期，过期后需重新查询对应记录获取新链接。</p>
 *
 * @param name 原始文件名（含后缀）
 * @param size 文件大小，单位为字节
 * @param mime 文件媒体类型（MIME type），例如 {@code application/pdf}
 * @param url 文件临时下载链接
 * @param uploadTime 文件上传时间；接口未返回时为 {@code null}
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record Attachment(
        @Nullable String name,
        @Nullable Long size,
        @Nullable String mime,
        @Nullable String url,
        @Nullable Instant uploadTime
) {
}
