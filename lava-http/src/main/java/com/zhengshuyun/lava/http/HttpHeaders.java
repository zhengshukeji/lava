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

package com.zhengshuyun.lava.http;

import com.zhengshuyun.lava.core.lang.ValidationUtils;
import okhttp3.Headers;
import org.jspecify.annotations.Nullable;

import java.util.*;
import java.util.regex.Pattern;

/**
 * 保留插入顺序和同名多值的不可变 HTTP 头。请求头在写入时校验，响应头直接复用 OkHttp 的解析结果。
 */
public final class HttpHeaders {

    private static final HttpHeaders EMPTY = new HttpHeaders(new Headers.Builder().build());
    // OkHttp 允许名称包含冒号等分隔符，发送时仍限定为 HTTP token。
    private static final Pattern NAME = Pattern.compile("[a-zA-Z0-9!#$%&'*+.^_`|~-]+");
    private static final Pattern LOG_CONTROL = Pattern.compile("[\\p{Cc}\\p{Zl}\\p{Zp}&&[^\\t]]");
    private final Headers delegate;

    private HttpHeaders(Headers delegate) {
        this.delegate = delegate;
    }

    /**
     * 返回不含任何请求头的空实例。
     *
     * @return 空的请求头实例
     */
    public static HttpHeaders of() {
        return EMPTY;
    }

    /**
     * 以名称/值交替排列的序列创建请求头。
     *
     * @param namesAndValues 交替排列的请求头名称和值，长度必须为偶数
     * @return 新的请求头实例
     */
    public static HttpHeaders of(String... namesAndValues) {
        ValidationUtils.requireNonNull(namesAndValues, "namesAndValues must not be null");
        if ((namesAndValues.length & 1) != 0) {
            throw new IllegalArgumentException("namesAndValues must contain name/value pairs");
        }
        Builder builder = builder();
        for (int index = 0; index < namesAndValues.length; index += 2) {
            builder.add(namesAndValues[index], namesAndValues[index + 1]);
        }
        return builder.build();
    }

    /**
     * 创建构建器。
     *
     * @return 新的构建器
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * 按大小写不敏感规则查找同名请求头的最后一个值。
     *
     * @param name 请求头名称
     * @return 最后一个匹配的值，不存在时返回 {@code null}
     */
    public @Nullable String get(String name) {
        ValidationUtils.requireNonNull(name, "header name must not be null");
        return delegate.get(name);
    }

    /**
     * 按大小写不敏感规则返回同名请求头的全部值。
     *
     * @param name 请求头名称
     * @return 按插入顺序排列的全部匹配值，可能为空列表
     */
    public List<String> values(String name) {
        ValidationUtils.requireNonNull(name, "header name must not be null");
        return delegate.values(name);
    }

    /**
     * 判断是否存在指定名称的请求头。
     *
     * @param name 请求头名称
     * @return 存在同名请求头时返回 true
     */
    public boolean contains(String name) {
        return get(name) != null;
    }

    /**
     * 返回全部请求头名称；同名请求头（写法不同）只保留首次出现的写法。
     *
     * @return 不可修改的名称集合，按首次出现顺序排列
     */
    public Set<String> names() {
        Set<String> canonical = new LinkedHashSet<>();
        Set<String> result = new LinkedHashSet<>();
        for (int index = 0; index < size(); index++) {
            String name = name(index);
            if (canonical.add(name.toLowerCase(Locale.ROOT))) {
                result.add(name);
            }
        }
        return Collections.unmodifiableSet(result);
    }

    /**
     * 返回请求头条目数。
     *
     * @return 名称/值对的数量
     */
    public int size() {
        return delegate.size();
    }

    /**
     * 判断是否不含任何请求头。
     *
     * @return 不含请求头时返回 true
     */
    public boolean isEmpty() {
        return size() == 0;
    }

    /**
     * 返回指定下标的请求头名称。
     *
     * @param index 条目下标，范围为 0 至 {@link #size()} - 1
     * @return 对应的请求头名称
     */
    public String name(int index) {
        checkIndex(index);
        return delegate.name(index);
    }

    /**
     * 返回指定下标的请求头值。
     *
     * @param index 条目下标，范围为 0 至 {@link #size()} - 1
     * @return 对应的请求头值
     */
    public String value(int index) {
        checkIndex(index);
        return delegate.value(index);
    }

    /**
     * 返回适用于元数据和诊断的安全快照。
     *
     * @return 敏感值已脱敏的请求头副本
     */
    public HttpHeaders redacted() {
        if (isEmpty()) {
            return this;
        }
        Headers.Builder result = new Headers.Builder();
        for (int index = 0; index < size(); index++) {
            String name = name(index);
            // 诊断副本跳过异常名称，保留响应中的中文文件名。转发为请求头仍须逐项通过 add。
            if (NAME.matcher(name).matches()) {
                String value = value(index);
                result.addUnsafeNonAscii(name, LOG_CONTROL.matcher(value).find()
                        ? HttpRedactionUtils.REDACTED : HttpRedactionUtils.redactHeaderValue(name, value));
            }
        }
        return fromOkHttp(result.build());
    }

    static HttpHeaders fromOkHttp(Headers headers) {
        return headers.size() == 0 ? EMPTY : new HttpHeaders(headers);
    }

    Headers toOkHttp() {
        return delegate;
    }

    private void checkIndex(int index) {
        if (index < 0 || index >= size()) {
            throw new IndexOutOfBoundsException(index);
        }
    }

    private static void requireName(@Nullable String name) {
        ValidationUtils.requireNonNull(name, "header name must not be null");
        if (!NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("invalid HTTP header name");
        }
    }

    @Override
    public boolean equals(@Nullable Object object) {
        return object instanceof HttpHeaders other && delegate.equals(other.delegate);
    }

    @Override
    public int hashCode() {
        return delegate.hashCode();
    }

    /**
     * 敏感值始终会被脱敏。
     */
    @Override
    public String toString() {
        StringBuilder result = new StringBuilder();
        HttpHeaders safe = redacted();
        for (int index = 0; index < safe.size(); index++) {
            result.append(safe.name(index)).append(": ").append(safe.value(index)).append('\n');
        }
        return result.toString();
    }

    /**
     * {@link HttpHeaders} 的构建器；名称和值在插入时即校验。
     */
    public static final class Builder {
        private final Headers.Builder delegate = new Headers.Builder();

        private Builder() {
        }

        /**
         * 追加一个请求头；同名请求头可以多次出现。
         *
         * @param name  请求头名称
         * @param value 请求头值
         * @return 当前构建器
         */
        public Builder add(String name, String value) {
            return put(name, value, false);
        }

        private Builder put(String name, String value, boolean replace) {
            requireName(name);
            ValidationUtils.requireNonNull(value, "header value must not be null");
            try {
                if (replace) {
                    delegate.set(name, value);
                } else {
                    delegate.add(name, value);
                }
            } catch (IllegalArgumentException exception) {
                // OkHttp 的异常文本可能包含自定义鉴权头的原值。
                throw new IllegalArgumentException("invalid HTTP header value");
            }
            return this;
        }

        /**
         * 设置请求头：先移除全部同名条目再追加，保证名称唯一。
         *
         * @param name  请求头名称
         * @param value 请求头值
         * @return 当前构建器
         */
        public Builder set(String name, String value) {
            return put(name, value, true);
        }

        /**
         * 按大小写不敏感规则移除全部同名请求头。
         *
         * @param name 请求头名称
         * @return 当前构建器
         */
        public Builder remove(String name) {
            requireName(name);
            delegate.removeAll(name);
            return this;
        }

        /**
         * 追加映射中的全部请求头。
         *
         * @param headers 请求头名称到值的映射
         * @return 当前构建器
         */
        public Builder addAll(Map<String, String> headers) {
            ValidationUtils.requireNonNull(headers, "headers must not be null");
            headers.forEach(this::add);
            return this;
        }

        /**
         * 追加另一个 {@link HttpHeaders} 中的全部请求头。
         *
         * @param headers 待追加的请求头
         * @return 当前构建器
         */
        public Builder addAll(HttpHeaders headers) {
            ValidationUtils.requireNonNull(headers, "headers must not be null");
            for (int index = 0; index < headers.size(); index++) {
                add(headers.name(index), headers.value(index));
            }
            return this;
        }

        /**
         * 构建不可变请求头实例。
         *
         * @return 新的请求头实例；不含任何条目时返回空实例
         */
        public HttpHeaders build() {
            return fromOkHttp(delegate.build());
        }
    }
}
